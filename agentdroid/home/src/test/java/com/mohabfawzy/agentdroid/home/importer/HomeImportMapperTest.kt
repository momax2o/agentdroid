package com.mohabfawzy.agentdroid.home.importer

import com.mohabfawzy.agentdroid.data.DetectedFolder
import com.mohabfawzy.agentdroid.data.DetectedHome
import com.mohabfawzy.agentdroid.data.DetectedItem
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.DetectedPage
import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeImportMapperTest {
    private val installed = listOf(
        InstalledApp("app://com.whatsapp:Main", "WhatsApp"),
        InstalledApp("app://com.google.maps:Main", "Maps"),
        InstalledApp("app://com.google.gm:Main", "Gmail"),
        InstalledApp("app://com.spotify:Main", "Spotify"),
        InstalledApp("app://com.cam:Main", "Camera"),
        InstalledApp("app://com.phone:Main", "Phone"),
        InstalledApp("app://com.msg:Main", "Messages"),
        InstalledApp("app://com.web:Main", "Chrome"),
        InstalledApp("app://com.notes:Main", "Notes"),
        InstalledApp("app://com.slack:Main", "Slack"),
        // The same name in two profiles.
        InstalledApp("app://com.work.mail:Main", "Mail"),
        InstalledApp("app://com.work.mail:Main:10", "Mail"),
    )

    private var next = 0
    private fun ids(): () -> String = { "id${next++}" }

    private fun app(label: String?, row: Int?, col: Int?, guess: Boolean = false) =
        DetectedItem(DetectedKind.App, label, row, col, guess = guess)

    private fun page(items: List<DetectedItem>, columns: Int? = 4, rows: Int? = 6) = DetectedPage(columns, rows, items)

    private fun home(
        pages: List<DetectedPage>,
        dock: List<DetectedItem>? = null,
        folders: List<DetectedFolder> = emptyList(),
    ) = DetectedHome(pages, dock, folders, imageCount = pages.size)

    private fun plan(
        detected: DetectedHome,
        current: HomeLayout = HomeLayout(seeded = true),
        settings: HomeSettings = HomeSettings(),
    ) = HomeImportMapper.plan(detected, installed, current, settings, ids())

    private fun HomeLayout.apps(): List<Pair<Triple<Int, Int, Int>, String>> =
        grid.filter { it.item is HomeItem.App }.map { Triple(it.page, it.x, it.y) to (it.item as HomeItem.App).key }

    // Matching -------------------------------------------------------------------------

    @Test
    fun exactNamesMatchIgnoringCaseSpacesAndPunctuation() {
        val plan = plan(home(listOf(page(listOf(app("whats app", 0, 0), app("MAPS", 0, 1), app("G-mail", 0, 2))))))

        assertEquals(
            listOf("app://com.whatsapp:Main", "app://com.google.maps:Main", "app://com.google.gm:Main"),
            plan.layout.apps().map { it.second },
        )
        assertTrue(plan.report.matched.none { it.approximate })
        assertTrue(plan.report.unmatched.isEmpty())
    }

    @Test
    fun aNearMissMatchesButIsReportedAsAGuess() {
        val plan = plan(home(listOf(page(listOf(app("Whatsap", 0, 0), app("Gmial", 0, 1))))))

        assertEquals(
            listOf("app://com.whatsapp:Main", "app://com.google.gm:Main"),
            plan.layout.apps().map { it.second },
        )
        val guesses = plan.report.matched.filter { it.approximate }
        assertEquals(listOf("Whatsap" to "WhatsApp", "Gmial" to "Gmail"), guesses.map { it.read to it.appLabel })
    }

    @Test
    fun aNameThatIsNotInstalledIsListedAndNeverPlaced() {
        val plan = plan(home(listOf(page(listOf(app("Zorblax", 0, 0), app("Maps", 0, 1))))))

        assertEquals(1, plan.layout.grid.size)
        val missing = plan.report.unmatched.single()
        assertEquals("Zorblax", missing.label)
        assertEquals(UnmatchedReason.NotInstalled, missing.reason)
        assertEquals(1, missing.place.page)
    }

    @Test
    fun aNameInstalledTwiceIsAmbiguousAndNotGuessed() {
        val plan = plan(home(listOf(page(listOf(app("Mail", 0, 0))))))

        assertTrue(plan.layout.grid.isEmpty())
        assertEquals(UnmatchedReason.Ambiguous, plan.report.unmatched.single().reason)
    }

    @Test
    fun anUnreadableIconIsListedAsUnreadableNotUnmatched() {
        val plan = plan(home(listOf(page(listOf(app(null, 2, 1), app("Maps", 0, 0))))))

        assertEquals(1, plan.layout.grid.size)
        assertEquals(Unreadable.Icon(page = 1, row = 2, col = 1), plan.report.unreadable.minus(Unreadable.Dock).single())
        assertTrue(plan.report.unmatched.isEmpty())
    }

    // Placing --------------------------------------------------------------------------

    @Test
    fun positionsAreKeptWhenThePageIsFourColumns() {
        val plan = plan(home(listOf(page(listOf(app("Maps", 1, 3), app("Gmail", 5, 0))))))

        assertEquals(
            listOf(Triple(0, 3, 1) to "app://com.google.maps:Main", Triple(0, 0, 5) to "app://com.google.gm:Main"),
            plan.layout.apps(),
        )
        assertTrue(plan.report.changes.none { it is ImportChange.Moved })
    }

    @Test
    fun aFiveColumnPageIsReflowedInReadingOrderAndEveryMoveIsReported() {
        val items = listOf(
            app("Maps", 0, 0), app("Gmail", 0, 1), app("Chrome", 0, 2), app("Notes", 0, 3), app("Slack", 0, 4),
            app("Camera", 1, 0),
        )
        val plan = plan(home(listOf(page(items, columns = 5, rows = 6))))

        val placed = plan.layout.apps().map { it.first }
        assertEquals(
            listOf(Triple(0, 0, 0), Triple(0, 1, 0), Triple(0, 2, 0), Triple(0, 3, 0), Triple(0, 0, 1), Triple(0, 1, 1)),
            placed,
        )
        val moves = plan.report.changes.filterIsInstance<ImportChange.Moved>()
        assertEquals(listOf("Slack", "Camera"), moves.map { it.label })
        assertEquals(ImportChange.Moved("Slack", 1, 0, 4, 1, 1, 0), moves[0])
    }

    @Test
    fun morePlacedItemsThanAPageHoldsSpillOntoAnExtraPageAndSaySo() {
        val labels = listOf("Maps", "Gmail", "Chrome", "Notes", "Slack", "Camera", "Phone", "Messages", "Spotify", "WhatsApp")
        // Ten items on a five-column page, into a 2 x 2 grid: four per page, so three pages.
        val plan = HomeImportMapper.plan(
            home(listOf(page(labels.mapIndexed { i, l -> app(l, i / 5, i % 5) }, columns = 5, rows = 2))),
            installed, HomeLayout(seeded = true), HomeSettings(), ids(), size = com.mohabfawzy.agentdroid.home.layout.GridSize(2, 2),
        )

        assertEquals(setOf(0, 1, 2), plan.layout.grid.map { it.page }.toSet())
        assertTrue(plan.report.changes.any { it is ImportChange.ExtraPage })
        assertEquals(3, plan.report.imported.pages)
        assertEquals(
            listOf(PageRef(PageKind.Apps, 0), PageRef(PageKind.Apps, 1), PageRef(PageKind.Apps, 2)),
            plan.settings.pages.filter { it.kind == PageKind.Apps },
        )
    }

    @Test
    fun anItemWithNoReadPositionIsPlacedInTheNextFreeCellAndSaidSo() {
        val plan = plan(home(listOf(page(listOf(app("Maps", 0, 0), app("Gmail", null, null))))))

        assertEquals(listOf(Triple(0, 0, 0), Triple(0, 1, 0)), plan.layout.apps().map { it.first })
        assertEquals(listOf(ImportChange.PositionNotRead("Gmail", 1)), plan.report.changes.filterIsInstance<ImportChange.PositionNotRead>())
    }

    @Test
    fun eachScreenshotPageBecomesOneAppsPage() {
        val plan = plan(home(listOf(page(listOf(app("Maps", 0, 0))), page(listOf(app("Gmail", 0, 0))))))

        assertEquals(setOf(0, 1), plan.layout.grid.map { it.page }.toSet())
        assertEquals(
            listOf(PageRef(PageKind.Apps, 0), PageRef(PageKind.Apps, 1)),
            plan.settings.pages.filter { it.kind == PageKind.Apps },
        )
        assertEquals(PageKind.Today, plan.settings.pages.first { it.kind == PageKind.Today }.kind)
        assertTrue(plan.layout.seeded)
    }

    // Dock -----------------------------------------------------------------------------

    @Test
    fun aFiveItemDockSetsDockSizeFiveAndFillsPositionsInOrder() {
        val dock = listOf("Phone", "Messages", "Camera", "Chrome", "Notes").map { app(it, null, null) }
        val plan = plan(home(listOf(page(emptyList())), dock = dock))

        assertEquals(5, plan.settings.dockSize)
        assertEquals(listOf(0, 1, 2, 3, 4), plan.layout.dock.map { it.position })
        assertEquals("app://com.phone:Main", (plan.layout.dock[0].item as HomeItem.App).key)
        assertTrue(plan.report.changes.contains(ImportChange.DockSize(from = 4, to = 5)))
        assertEquals(5, plan.report.imported.dockItems)
    }

    @Test
    fun anUnreadDockLeavesTheCurrentDockAloneAndSaysSo() {
        val current = HomeLayout(dock = listOf(DockEntry(0, HomeItem.App("app://old:Main"))), seeded = true)
        val plan = plan(home(listOf(page(listOf(app("Maps", 0, 0))))), current = current)

        assertEquals(current.dock, plan.layout.dock)
        assertFalse(plan.report.dockRead)
        assertEquals(Unreadable.Dock, plan.report.unreadable.single { it == Unreadable.Dock })
        assertEquals(0, plan.report.imported.dockItems)
    }

    @Test
    fun aDockWhereNothingMatchesIsNotClaimedAsImported() {
        val current = HomeLayout(dock = listOf(DockEntry(0, HomeItem.App("app://old:Main"))), seeded = true)
        val plan = plan(home(listOf(page(emptyList())), dock = listOf(app("Zorblax", null, null))), current = current)

        assertEquals(current.dock, plan.layout.dock)
        assertEquals(0, plan.report.imported.dockItems)
        assertEquals(UnmatchedReason.NotInstalled, plan.report.unmatched.single().reason)
        assertTrue(plan.report.unmatched.single().place.dock)
    }

    @Test
    fun anAppInTheDockIsNotAlsoPlacedOnAPage() {
        val plan = plan(home(listOf(page(listOf(app("Phone", 0, 0), app("Maps", 0, 1)))), dock = listOf(app("Phone", null, null))))

        assertEquals(listOf("app://com.google.maps:Main"), plan.layout.apps().map { it.second })
    }

    // Folders --------------------------------------------------------------------------

    @Test
    fun aFolderWhoseContentsWereNotShownIsNotCreatedAndIsListedAsUnread() {
        val folder = DetectedItem(DetectedKind.Folder, "Work", 0, 0)
        val plan = plan(home(listOf(page(listOf(folder, app("Maps", 0, 1))))))

        assertTrue(plan.layout.folders.isEmpty())
        assertEquals(1, plan.layout.grid.size)
        assertEquals(Unreadable.Folder(name = "Work", page = 1), plan.report.unreadable.minus(Unreadable.Dock).single())
        assertEquals(0, plan.report.imported.folders)
    }

    @Test
    fun anOpenedFolderBecomesAFolderWithItsMatchedAppsAndUnmatchedOnesAreListed() {
        val folder = DetectedItem(DetectedKind.Folder, "work", 0, 0)
        val plan = plan(
            home(
                listOf(page(listOf(folder))),
                folders = listOf(DetectedFolder("Work", listOf("Slack", "Gmail", "Zorblax"))),
            ),
        )

        val entry = plan.layout.folders.single()
        assertEquals("work", entry.label)
        assertEquals(listOf("app://com.slack:Main", "app://com.google.gm:Main"), entry.keys)
        assertEquals(HomeItem.Folder(entry.id), plan.layout.grid.single().item)
        assertEquals(1, plan.report.imported.folders)
        assertEquals("Zorblax", plan.report.unmatched.single().label)
        assertEquals("work", plan.report.unmatched.single().place.folder)
    }

    // Not supported --------------------------------------------------------------------

    @Test
    fun shortcutsAreUnsupportedAndWidgetsAreReportedWithTheirSizeButNotAdded() {
        val widget = DetectedItem(DetectedKind.Widget, "Clock", 0, 0, spanX = 4, spanY = 2)
        val shortcut = DetectedItem(DetectedKind.Shortcut, "Call Mum", 3, 0)
        val plan = plan(home(listOf(page(listOf(widget, shortcut, app("Maps", 3, 1))))))

        assertEquals(1, plan.layout.grid.size)
        assertEquals(Unsupported(label = "Call Mum", kind = DetectedKind.Shortcut, page = 1), plan.report.unsupported.single())
        assertEquals(ImportChange.WidgetNotAdded("Clock", page = 1, spanX = 4, spanY = 2), plan.report.changes.filterIsInstance<ImportChange.WidgetNotAdded>().single())
    }

    // What the import replaces ---------------------------------------------------------

    @Test
    fun widgetStacksOnTheOldPagesAreKeptAndSaidSo() {
        val current = HomeLayout(
            grid = listOf(
                GridEntry("old-app", 0, 0, 0, item = HomeItem.App("app://x:Main")),
                GridEntry("stack-entry", 0, 0, 3, 4, 2, HomeItem.Stack("s1")),
            ),
            today = listOf("t1"),
            seeded = true,
        )
        val plan = plan(home(listOf(page(listOf(app("Maps", 0, 0))))), current = current)

        assertEquals(null, plan.layout.grid.firstOrNull { it.id == "old-app" })
        val stack = plan.layout.grid.single { it.item is HomeItem.Stack }
        assertEquals(HomeItem.Stack("s1"), stack.item)
        assertEquals(4, stack.spanX)
        assertEquals(listOf("t1"), plan.layout.today)
        assertTrue(plan.report.changes.contains(ImportChange.KeptStacks(1)))
    }

    @Test
    fun aHomePageThatNoLongerExistsFallsBackToToday() {
        val settings = HomeSettings(
            pages = listOf(PageRef(PageKind.Today), PageRef(PageKind.Apps, 0), PageRef(PageKind.Apps, 1), PageRef(PageKind.Apps, 2)),
            homePage = PageRef(PageKind.Apps, 2),
            hiddenPages = setOf(PageRef(PageKind.Apps, 2)),
        )
        val plan = plan(home(listOf(page(listOf(app("Maps", 0, 0))))), settings = settings)

        assertEquals(PageRef(PageKind.Today), plan.settings.homePage)
        assertTrue(plan.settings.hiddenPages.isEmpty())
        assertEquals(listOf(PageRef(PageKind.Today), PageRef(PageKind.Apps, 0)), plan.settings.pages)
    }

    @Test
    fun nothingReadMeansNothingToConfirm() {
        val plan = plan(home(pages = emptyList()))

        assertFalse(plan.hasChanges)
        assertEquals(HomeLayout(seeded = true), plan.layout)
        assertNull(plan.report.matched.firstOrNull())
    }

    @Test
    fun thePlanNamesTheMethodAndHowManyImagesWereSent() {
        val plan = plan(DetectedHome(listOf(page(listOf(app("Maps", 0, 0)))), null, emptyList(), imageCount = 3))

        assertEquals(3, plan.report.imageCount)
        assertTrue(plan.hasChanges)
    }
}
