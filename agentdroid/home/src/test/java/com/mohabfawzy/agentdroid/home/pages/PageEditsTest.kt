package com.mohabfawzy.agentdroid.home.pages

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

class PageEditsTest {
    private val agents = PageRef(PageKind.Agents)
    private val today = PageRef(PageKind.Today)
    private val apps0 = PageRef(PageKind.Apps, 0)
    private val apps1 = PageRef(PageKind.Apps, 1)
    private val apps2 = PageRef(PageKind.Apps, 2)
    private val artifacts = PageRef(PageKind.Artifacts)

    private fun appAt(page: Int, id: String = "e$page") =
        GridEntry(id, page, 0, 0, item = HomeItem.App("app://$id:$id.Main"))

    private val threeAppPages = HomeSettings(pages = listOf(agents, today, apps0, apps1, apps2, artifacts))

    // --- rows ---

    @Test
    fun rowsListEveryPageInOrderAndMarkHome() {
        val rows = pageRows(HomeSettings(), HomeLayout())
        assertEquals(listOf(agents, today, apps0, artifacts), rows.map { it.ref })
        assertEquals(listOf(false, true, false, false), rows.map { it.isHome })
    }

    @Test
    fun agentsIsNotListedWhileAiIsOff() {
        val rows = pageRows(HomeSettings(aiEnabled = false), HomeLayout())
        assertEquals(listOf(today, apps0, artifacts), rows.map { it.ref })
    }

    @Test
    fun theHomePageCanNotBeHiddenButOthersCan() {
        val rows = pageRows(HomeSettings(), HomeLayout()).associateBy { it.ref }
        assertFalse(rows.getValue(today).canHide)
        assertTrue(rows.getValue(agents).canHide)
        assertTrue(rows.getValue(apps0).canHide)
    }

    @Test
    fun theFirstAndLastRowsCanNotMovePastTheEnds() {
        val rows = pageRows(HomeSettings(), HomeLayout())
        assertFalse(rows.first().canMoveUp)
        assertTrue(rows.first().canMoveDown)
        assertTrue(rows.last().canMoveUp)
        assertFalse(rows.last().canMoveDown)
    }

    @Test
    fun onlyAnEmptyAppsPageThatIsNotTheLastCanBeRemoved() {
        val layout = HomeLayout(grid = listOf(appAt(page = 0)))
        val rows = pageRows(threeAppPages, layout).associateBy { it.ref }
        assertFalse("page 0 holds an app", rows.getValue(apps0).canRemove)
        assertTrue(rows.getValue(apps1).canRemove)
        assertTrue(rows.getValue(apps2).canRemove)
        assertFalse("Today is not an apps page", rows.getValue(today).canRemove)
        // One apps page left: page 0 always exists.
        val only = pageRows(HomeSettings(), HomeLayout()).associateBy { it.ref }
        assertFalse(only.getValue(apps0).canRemove)
    }

    @Test
    fun anAppsPageHoldingAnUnresolvedAppIsNotEmpty() {
        // The layout still lists the entry even when its app is not installed right now.
        val layout = HomeLayout(grid = listOf(appAt(page = 1, id = "gone")))
        val rows = pageRows(threeAppPages, layout).associateBy { it.ref }
        assertFalse(rows.getValue(apps1).canRemove)
    }

    // --- moving ---

    @Test
    fun movePageSwapsWithTheNeighbour() {
        val moved = HomeSettings().movePage(apps0, -1)
        assertEquals(listOf(agents, apps0, today, artifacts), moved.pages)
        assertEquals(HomeSettings().movePage(apps0, 1).pages, listOf(agents, today, artifacts, apps0))
    }

    @Test
    fun movePageStopsAtTheEnds() {
        val s = HomeSettings()
        assertEquals(s, s.movePage(agents, -1))
        assertEquals(s, s.movePage(artifacts, 1))
    }

    @Test
    fun movePageSkipsAgentsWhileAiIsOff() {
        // With AI off Agents is not in the sheet, so Today is the first row: it can not go up,
        // and Apps moving up swaps with Today, not with the unlisted Agents.
        val off = HomeSettings(aiEnabled = false)
        assertEquals(off, off.movePage(today, -1))
        assertEquals(listOf(agents, apps0, today, artifacts), off.movePage(apps0, -1).pages)
    }

    // --- hiding ---

    @Test
    fun hidePageRefusesTheHomePage() {
        val s = HomeSettings()
        assertEquals(s, s.setPageHidden(today, true))
    }

    @Test
    fun hidePageHidesAndShowsOthers() {
        val hidden = HomeSettings().setPageHidden(agents, true)
        assertEquals(setOf(agents), hidden.hiddenPages)
        assertEquals(emptySet<PageRef>(), hidden.setPageHidden(agents, false).hiddenPages)
    }

    @Test
    fun atLeastOnePageAlwaysShows() {
        // AI is off, so Agents (the Home page) is not listed; Today is the only page still
        // shown, and it can not go: the pager would be empty.
        val s = HomeSettings(aiEnabled = false, homePage = agents, hiddenPages = setOf(apps0, artifacts))
        assertEquals(s, s.setPageHidden(today, true))
        assertFalse(pageRows(s, HomeLayout()).first { it.ref == today }.canHide)
        // Another page shown again: now Today may be hidden.
        assertTrue(s.setPageHidden(apps0, false).setPageHidden(today, true).hiddenPages.contains(today))
    }

    // --- Home ---

    @Test
    fun setHomeMakesThePageHomeAndShowsIt() {
        val s = HomeSettings(hiddenPages = setOf(apps0)).setHomePage(apps0)
        assertEquals(apps0, s.homePage)
        assertFalse(apps0 in s.hiddenPages)
    }

    // --- adding and removing apps pages ---

    @Test
    fun addAppsPageAppendsTheNextIndex() {
        val added = HomeSettings().addAppsPage()
        assertEquals(listOf(agents, today, apps0, artifacts, apps1), added.pages)
        assertEquals(listOf(agents, today, apps0, artifacts, apps1, apps2), added.addAppsPage().pages)
    }

    @Test
    fun removeAppsPageRenumbersLaterPagesInSettingsAndLayout() {
        val settings = threeAppPages.copy(hiddenPages = setOf(apps2), homePage = apps2)
        val layout = HomeLayout(grid = listOf(appAt(0), appAt(2, "late")))
        val (nextSettings, nextLayout) = removeAppsPage(settings, layout, apps1)!!
        assertEquals(listOf(agents, today, apps0, PageRef(PageKind.Apps, 1), artifacts), nextSettings.pages)
        assertEquals("the page that came after is renumbered everywhere", PageRef(PageKind.Apps, 1), nextSettings.homePage)
        assertEquals(setOf(PageRef(PageKind.Apps, 1)), nextSettings.hiddenPages)
        assertEquals(listOf(0, 1), nextLayout.grid.map { it.page })
    }

    @Test
    fun removingTheHomePageSendsHomeBackToToday() {
        val settings = threeAppPages.copy(homePage = apps1)
        val (next, _) = removeAppsPage(settings, HomeLayout(), apps1)!!
        assertEquals(today, next.homePage)
    }

    @Test
    fun removeAppsPageRefusesAPageWithApps() {
        val layout = HomeLayout(grid = listOf(appAt(1)))
        assertNull(removeAppsPage(threeAppPages, layout, apps1))
    }

    @Test
    fun removeAppsPageRefusesTheLastAppsPageAndOtherKinds() {
        assertNull(removeAppsPage(HomeSettings(), HomeLayout(), apps0))
        assertNull(removeAppsPage(threeAppPages, HomeLayout(), today))
    }
}
