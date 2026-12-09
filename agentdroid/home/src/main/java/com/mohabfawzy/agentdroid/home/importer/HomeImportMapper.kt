package com.mohabfawzy.agentdroid.home.importer

import com.mohabfawzy.agentdroid.data.DetectedHome
import com.mohabfawzy.agentdroid.data.DetectedItem
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.DetectedPage
import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.FolderEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.home.layout.GridSize
import com.mohabfawzy.agentdroid.home.layout.addGridStack

/**
 * Turns what Claude read from the screenshots into a home: Your apps pages, a dock and folders.
 * Pure: it writes nothing, and what it could not read it reports instead of inventing (spec 8.10).
 *
 * - Names are matched to installed apps; near-misses are used but flagged, ties are never guessed.
 * - A page that is 4 columns wide keeps the positions that were read; any other page is re-flowed in
 *   reading order, and every move is reported. Overflow goes onto one more page.
 * - A folder is only created when a screenshot showed it open. The dock is only changed when it was read.
 * - Widget stacks already on the old pages are kept. Widgets seen in screenshots are reported, not added.
 */
object HomeImportMapper {
    private const val DockMax = 5

    private class Placed(val label: String, val item: HomeItem, val row: Int?, val col: Int?, val order: Int)

    fun plan(
        detected: DetectedHome,
        installed: List<InstalledApp>,
        current: HomeLayout,
        currentSettings: HomeSettings,
        newId: () -> String,
        size: GridSize = GridSize(),
    ): ImportPlan {
        val matcher = AppMatcher(installed)
        val matched = mutableListOf<MatchedApp>()
        val changes = mutableListOf<ImportChange>()
        val unreadable = mutableListOf<Unreadable>()
        val unmatched = mutableListOf<Unmatched>()
        val unsupported = mutableListOf<Unsupported>()
        val usedKeys = mutableSetOf<String>()
        val folderEntries = mutableListOf<FolderEntry>()
        val seenFolderNames = mutableSetOf<String>()

        /** The key of the installed app [label] names, or null (reported) when it names none. */
        fun resolveApp(label: String, place: Place): String? {
            val (app, approximate) = when (val m = matcher.match(label)) {
                is AppMatch.Exact -> m.app to false
                is AppMatch.Near -> m.app to true
                AppMatch.Ambiguous -> {
                    unmatched += Unmatched(label, UnmatchedReason.Ambiguous, place)
                    return null
                }
                AppMatch.None -> {
                    unmatched += Unmatched(label, UnmatchedReason.NotInstalled, place)
                    return null
                }
            }
            // The same app seen twice (a page and the dock) is placed once.
            if (!usedKeys.add(app.key)) return null
            matched += MatchedApp(label, app.label, app.key, approximate)
            return app.key
        }

        fun resolveFolder(name: String, page: Int?): HomeItem? {
            val contents = detected.folders.firstOrNull { AppMatcher.normalize(it.name) == AppMatcher.normalize(name) }
            if (contents == null) {
                unreadable += Unreadable.Folder(name, page)
                return null
            }
            seenFolderNames += AppMatcher.normalize(contents.name)
            val keys = contents.apps.mapNotNull { resolveApp(it, Place(page = page, dock = page == null, folder = name)) }
            if (keys.isEmpty()) return null
            val id = newId()
            folderEntries += FolderEntry(id, name, keys)
            return HomeItem.Folder(id)
        }

        // Dock first, so an app in the dock is not also placed on a page.
        var dockEntries: List<DockEntry>? = null
        val dockItems = detected.dock
        if (dockItems == null) {
            unreadable += Unreadable.Dock
        } else {
            val resolved = mutableListOf<HomeItem>()
            dockItems.forEachIndexed { index, item ->
                val label = item.label
                when {
                    item.kind == DetectedKind.Widget || item.kind == DetectedKind.Shortcut ->
                        unsupported += Unsupported(label, item.kind, null)
                    label == null -> unreadable += Unreadable.DockIcon(index + 1)
                    resolved.size >= DockMax -> unmatched += Unmatched(label, UnmatchedReason.NoRoom, Place(dock = true))
                    item.kind == DetectedKind.Folder -> resolveFolder(label, null)?.let { resolved += it }
                    else -> resolveApp(label, Place(dock = true))?.let { resolved += HomeItem.App(it) }
                }
            }
            if (resolved.isNotEmpty()) dockEntries = resolved.mapIndexed { i, item -> DockEntry(i, item) }
        }

        // Pages.
        val outPages = mutableListOf<MutableMap<Pair<Int, Int>, Placed>>()
        detected.pages.forEachIndexed { index, page ->
            val srcPage = index + 1
            val placeables = mutableListOf<Placed>()
            page.items.forEachIndexed { order, item ->
                collect(item, order, srcPage, ::resolveApp, ::resolveFolder, unreadable, unsupported, changes)?.let { placeables += it }
            }
            placePage(page, srcPage, placeables, size, outPages, changes)
        }

        for (folder in detected.folders) {
            if (AppMatcher.normalize(folder.name) !in seenFolderNames) unreadable += Unreadable.FolderNotOnAPage(folder.name)
        }

        val placedAnything = outPages.any { it.isNotEmpty() }
        if (!placedAnything && dockEntries == null) {
            // Nothing usable: keep everything as it is, and keep the problems for the report.
            return ImportPlan(currentSettings, current, report(detected, matched, changes.filterNot { it is ImportChange.ExtraPage }, unreadable, unmatched, unsupported, pages = 0, dockItems = 0, folders = 0), false)
        }

        // Layout.
        var grid = current.grid
        var folders = current.folders + folderEntries
        var pageCount = 0
        if (placedAnything) {
            val entries = outPages.flatMapIndexed { p, cells ->
                cells.map { (cell, placed) -> GridEntry(newId(), p, cell.first, cell.second, item = placed.item) }
            }
            var withStacks = HomeLayout(grid = entries)
            pageCount = outPages.size
            val oldStacks = current.grid.filter { it.item is HomeItem.Stack }
            for (old in oldStacks) {
                val spanY = old.spanY.coerceIn(1, size.rows)
                var placed: HomeLayout? = null
                for (p in 0 until pageCount) {
                    placed = withStacks.addGridStack((old.item as HomeItem.Stack).stackId, p, spanY, size, old.id)
                    if (placed != null) break
                }
                if (placed == null) {
                    placed = withStacks.addGridStack((old.item as HomeItem.Stack).stackId, pageCount, spanY, size, old.id)
                    pageCount++
                }
                withStacks = placed ?: withStacks
            }
            if (oldStacks.isNotEmpty()) changes += ImportChange.KeptStacks(oldStacks.size)
            grid = withStacks.grid
            val keptFolderIds = if (dockEntries == null) {
                current.dock.mapNotNull { (it.item as? HomeItem.Folder)?.folderId }.toSet()
            } else emptySet()
            folders = current.folders.filter { it.id in keptFolderIds } + folderEntries
        }
        val dock = dockEntries ?: current.dock
        val layout = HomeLayout(dock = dock, grid = grid, folders = folders, today = current.today, seeded = true)

        // Settings.
        var settings = currentSettings
        if (dockEntries != null) {
            val newSize = if (dockEntries.size >= DockMax) 5 else 4
            if (newSize != settings.dockSize) changes += ImportChange.DockSize(settings.dockSize, newSize)
            settings = settings.copy(dockSize = newSize)
        }
        if (placedAnything) settings = withAppsPages(settings, pageCount)

        val importedApps = usedKeys.size
        return ImportPlan(
            settings = settings,
            layout = layout,
            report = report(
                detected, matched, changes, unreadable, unmatched, unsupported,
                pages = if (placedAnything) pageCount else 0,
                dockItems = dockEntries?.size ?: 0,
                folders = folderEntries.size,
                apps = importedApps,
            ),
            hasChanges = true,
        )
    }

    private fun collect(
        item: DetectedItem,
        order: Int,
        srcPage: Int,
        resolveApp: (String, Place) -> String?,
        resolveFolder: (String, Int?) -> HomeItem?,
        unreadable: MutableList<Unreadable>,
        unsupported: MutableList<Unsupported>,
        changes: MutableList<ImportChange>,
    ): Placed? {
        val label = item.label
        return when (item.kind) {
            DetectedKind.Widget -> {
                changes += ImportChange.WidgetNotAdded(label, srcPage, item.spanX, item.spanY)
                null
            }
            DetectedKind.Shortcut -> {
                unsupported += Unsupported(label, DetectedKind.Shortcut, srcPage)
                null
            }
            DetectedKind.App, DetectedKind.Folder -> {
                if (label == null) {
                    unreadable += Unreadable.Icon(srcPage, item.row, item.col)
                    return null
                }
                val home = if (item.kind == DetectedKind.App) {
                    resolveApp(label, Place(page = srcPage))?.let { HomeItem.App(it) }
                } else {
                    resolveFolder(label, srcPage)
                }
                home?.let { Placed(label, it, item.row.takeIf { _ -> item.col != null }, item.col.takeIf { _ -> item.row != null }, order) }
            }
        }
    }

    /** Puts one source page's items onto one or more output pages, keeping or re-flowing positions. */
    private fun placePage(
        page: DetectedPage,
        srcPage: Int,
        placeables: List<Placed>,
        size: GridSize,
        outPages: MutableList<MutableMap<Pair<Int, Int>, Placed>>,
        changes: MutableList<ImportChange>,
    ) {
        val capacity = size.columns * size.rows
        val first = mutableMapOf<Pair<Int, Int>, Placed>()
        outPages += first
        val firstIndex = outPages.lastIndex

        val positioned = placeables.filter { it.row != null && it.col != null }
        val cells = positioned.map { it.col!! to it.row!! }
        val keep = page.columns == size.columns &&
            (page.rows ?: size.rows) <= size.rows &&
            cells.all { (x, y) -> x in 0 until size.columns && y in 0 until size.rows } &&
            cells.toSet().size == cells.size

        var extraAdded = false
        fun pageAt(offset: Int): MutableMap<Pair<Int, Int>, Placed> {
            while (outPages.size <= firstIndex + offset) {
                outPages += mutableMapOf()
            }
            if (offset > 0 && !extraAdded) {
                extraAdded = true
                changes += ImportChange.ExtraPage(srcPage)
            }
            return outPages[firstIndex + offset]
        }

        if (keep) {
            positioned.forEach { first[it.col!! to it.row!!] = it }
            for (p in placeables.filter { it.row == null || it.col == null }) {
                changes += ImportChange.PositionNotRead(p.label, srcPage)
                var offset = 0
                while (true) {
                    val target = pageAt(offset)
                    val free = (0 until capacity).map { it % size.columns to it / size.columns }.firstOrNull { it !in target }
                    if (free != null) {
                        target[free] = p
                        break
                    }
                    offset++
                }
            }
            return
        }

        val sorted = placeables.sortedWith(compareBy({ it.row ?: Int.MAX_VALUE }, { it.col ?: Int.MAX_VALUE }, { it.order }))
        sorted.forEachIndexed { i, p ->
            val offset = i / capacity
            val slot = i % capacity
            val x = slot % size.columns
            val y = slot / size.columns
            pageAt(offset)[x to y] = p
            if (p.row == null || p.col == null) {
                changes += ImportChange.PositionNotRead(p.label, srcPage)
            } else if (offset > 0 || y != p.row || x != p.col) {
                changes += ImportChange.Moved(p.label, srcPage, p.row, p.col, firstIndex + offset + 1, y, x)
            }
        }
    }

    private fun withAppsPages(settings: HomeSettings, count: Int): HomeSettings {
        val firstAppsAt = settings.pages.indexOfFirst { it.kind == PageKind.Apps }
        val others = settings.pages.filter { it.kind != PageKind.Apps }
        val appsPages = (0 until count).map { PageRef(PageKind.Apps, it) }
        val at = if (firstAppsAt < 0) others.size else settings.pages.take(firstAppsAt).count { it.kind != PageKind.Apps }
        val pages = others.take(at) + appsPages + others.drop(at)
        fun PageRef.exists() = kind != PageKind.Apps || appsIndex < count
        return settings.copy(
            pages = pages,
            hiddenPages = settings.hiddenPages.filterTo(LinkedHashSet()) { it.exists() },
            homePage = if (settings.homePage.exists()) settings.homePage else PageRef(PageKind.Today),
        )
    }

    private fun report(
        detected: DetectedHome,
        matched: List<MatchedApp>,
        changes: List<ImportChange>,
        unreadable: List<Unreadable>,
        unmatched: List<Unmatched>,
        unsupported: List<Unsupported>,
        pages: Int,
        dockItems: Int,
        folders: Int,
        apps: Int = 0,
    ) = ImportReport(
        imageCount = detected.imageCount,
        dockRead = detected.dock != null,
        imported = ImportedCounts(pages = pages, apps = apps, dockItems = dockItems, folders = folders),
        matched = matched,
        changes = changes,
        unreadable = unreadable,
        unmatched = unmatched,
        unsupported = unsupported,
    )
}
