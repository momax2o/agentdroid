package com.mohabfawzy.agentdroid.home.pages

import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef

/**
 * One row of the Pages sheet (R28) and what it may do right now. The sheet only draws
 * these; every rule lives here, where it is tested.
 */
data class PageRow(
    val ref: PageRef,
    val isHome: Boolean,
    val hidden: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
    /** False for the Home page, and for the one page that is the only one still shown. */
    val canHide: Boolean,
    /** Only an empty Your apps page, and never the last one (page 0 always exists). */
    val canRemove: Boolean,
)

/**
 * The pages the sheet lists, in pager order: all of them, except Agents while AI is off
 * (it can not show then, so there is nothing to move or hide).
 */
private fun HomeSettings.listedPages(): List<PageRef> =
    pages.filter { aiEnabled || it.kind != PageKind.Agents }

/** Whether a listed page is shown: hidden pages are not, except the Home page. */
private fun HomeSettings.isShown(page: PageRef): Boolean = page == homePage || page !in hiddenPages

fun pageRows(settings: HomeSettings, layout: HomeLayout): List<PageRow> {
    val listed = settings.listedPages()
    val appsPages = listed.count { it.kind == PageKind.Apps }
    val shownCount = listed.count { settings.isShown(it) }
    return listed.mapIndexed { index, page ->
        val shown = settings.isShown(page)
        PageRow(
            ref = page,
            isHome = page == settings.homePage,
            hidden = !shown,
            canMoveUp = index > 0,
            canMoveDown = index < listed.lastIndex,
            canHide = page != settings.homePage && (!shown || shownCount > 1),
            canRemove = page.kind == PageKind.Apps && appsPages > 1 && layout.grid.none { it.page == page.appsIndex },
        )
    }
}

/**
 * Moves [page] [delta] places among the listed pages, swapping with that neighbour.
 * Unchanged at the ends and for a page that is not listed.
 */
fun HomeSettings.movePage(page: PageRef, delta: Int): HomeSettings {
    val listed = listedPages()
    val from = listed.indexOf(page)
    val to = from + delta
    if (from < 0 || to !in listed.indices || delta == 0) return this
    val a = pages.indexOf(listed[from])
    val b = pages.indexOf(listed[to])
    val swapped = pages.toMutableList().apply {
        this[a] = listed[to]
        this[b] = listed[from]
    }
    return copy(pages = swapped)
}

/**
 * Shows or hides [page]. The Home page can not be hidden, and the last page still shown
 * can not be hidden either, so the pager is never empty.
 */
fun HomeSettings.setPageHidden(page: PageRef, hidden: Boolean): HomeSettings {
    if (!hidden) return copy(hiddenPages = hiddenPages - page)
    val row = pageRows(this, HomeLayout()).firstOrNull { it.ref == page } ?: return this
    return if (row.canHide) copy(hiddenPages = hiddenPages + page) else this
}

/** Makes [page] the Home page; a Home page is never hidden, so it is shown too. */
fun HomeSettings.setHomePage(page: PageRef): HomeSettings =
    copy(homePage = page, hiddenPages = hiddenPages - page)

/** Appends the next Your apps page, `PageRef(Apps, n)`. */
fun HomeSettings.addAppsPage(): HomeSettings {
    val next = (pages.filter { it.kind == PageKind.Apps }.maxOfOrNull { it.appsIndex } ?: -1) + 1
    return copy(pages = pages + PageRef(PageKind.Apps, next))
}

/**
 * The settings after Your apps page [page] is gone: later apps pages are renumbered
 * (pages, hidden, Home) so the indexes stay 0..n-1, and a removed Home page sends Home
 * back to Today. The layout half is [withoutAppsPage].
 */
fun HomeSettings.withoutAppsPage(page: PageRef): HomeSettings {
    val removed = page.appsIndex
    fun PageRef.renumbered(): PageRef =
        if (kind == PageKind.Apps && appsIndex > removed) copy(appsIndex = appsIndex - 1) else this
    return copy(
        pages = (pages - page).map { it.renumbered() },
        hiddenPages = (hiddenPages - page).mapTo(LinkedHashSet()) { it.renumbered() },
        homePage = if (homePage == page) PageRef(PageKind.Today) else homePage.renumbered(),
    )
}

/** The layout after Your apps page [appsIndex] is gone: entries on later pages move down one. */
fun HomeLayout.withoutAppsPage(appsIndex: Int): HomeLayout =
    copy(grid = grid.map { if (it.page > appsIndex) it.copy(page = it.page - 1) else it })

/**
 * Removes the empty Your apps page [page]: [withoutAppsPage] on both. Null when [page] is
 * not an empty Your apps page, or is the last one.
 */
fun removeAppsPage(settings: HomeSettings, layout: HomeLayout, page: PageRef): Pair<HomeSettings, HomeLayout>? {
    val row = pageRows(settings, layout).firstOrNull { it.ref == page } ?: return null
    if (!row.canRemove) return null
    return settings.withoutAppsPage(page) to layout.withoutAppsPage(page.appsIndex)
}
