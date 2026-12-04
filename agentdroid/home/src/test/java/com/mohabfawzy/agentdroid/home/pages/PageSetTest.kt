package com.mohabfawzy.agentdroid.home.pages

import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSetTest {
    private val agents = PageRef(PageKind.Agents)
    private val today = PageRef(PageKind.Today)
    private val apps0 = PageRef(PageKind.Apps, 0)
    private val apps1 = PageRef(PageKind.Apps, 1)
    private val artifacts = PageRef(PageKind.Artifacts)

    @Test
    fun defaultsShowAllFourWithAiOn() {
        assertEquals(
            listOf(agents, today, apps0, artifacts),
            PageSet.visible(HomeSettings(), hasPinnedArtifacts = false),
        )
    }

    @Test
    fun aiOffHidesAgents() {
        val visible = PageSet.visible(HomeSettings(aiEnabled = false), hasPinnedArtifacts = true)
        assertFalse(agents in visible)
        assertTrue(today in visible)
        assertTrue(apps0 in visible)
    }

    @Test
    fun aiOffShowsArtifactsOnlyWhenPinned() {
        val off = HomeSettings(aiEnabled = false)
        assertFalse(artifacts in PageSet.visible(off, hasPinnedArtifacts = false))
        assertTrue(artifacts in PageSet.visible(off, hasPinnedArtifacts = true))
        // With AI on the Artifacts page always shows, pinned or not.
        assertTrue(artifacts in PageSet.visible(HomeSettings(), hasPinnedArtifacts = false))
    }

    @Test
    fun hiddenPagesAreDropped() {
        val s = HomeSettings(hiddenPages = setOf(apps0, artifacts))
        assertEquals(listOf(agents, today), PageSet.visible(s, hasPinnedArtifacts = true))
    }

    @Test
    fun homePageCannotBeHidden() {
        val s = HomeSettings(homePage = artifacts, hiddenPages = setOf(artifacts, today))
        val visible = PageSet.visible(s, hasPinnedArtifacts = false)
        assertTrue("the Home page stays", artifacts in visible)
        assertFalse("other hidden pages still go", today in visible)
        assertEquals(visible.indexOf(artifacts), PageSet.homeIndex(visible, s))
    }

    @Test
    fun neverEmpty() {
        val s = HomeSettings(
            aiEnabled = false,
            pages = listOf(agents, artifacts),
            hiddenPages = emptySet(),
            homePage = today,
        )
        assertEquals(listOf(today), PageSet.visible(s, hasPinnedArtifacts = false))
        assertEquals(listOf(today), PageSet.visible(HomeSettings(pages = emptyList()), true))
    }

    @Test
    fun homeIndexFindsHomeThenFallsBackToTodayThenZero() {
        val s = HomeSettings(homePage = apps0)
        val visible = PageSet.visible(s, hasPinnedArtifacts = false)
        assertEquals(2, PageSet.homeIndex(visible, s))

        // Home is Agents but AI is off: Agents is not there, so Today.
        val off = HomeSettings(aiEnabled = false, homePage = agents)
        val offVisible = PageSet.visible(off, hasPinnedArtifacts = false)
        assertEquals(offVisible.indexOf(today), PageSet.homeIndex(offVisible, off))

        // Neither Home nor Today: index 0.
        val odd = listOf(apps0, apps1)
        assertEquals(0, PageSet.homeIndex(odd, HomeSettings(homePage = agents)))
    }

    @Test
    fun appsPageCountCountsAppsPagesIncludingHiddenOnes() {
        assertEquals(1, PageSet.appsPageCount(HomeSettings()))
        val s = HomeSettings(
            pages = listOf(agents, today, apps0, apps1, artifacts),
            hiddenPages = setOf(apps1),
        )
        assertEquals(2, PageSet.appsPageCount(s))
        assertEquals(1, PageSet.appsPageCount(HomeSettings(pages = listOf(today))))
    }
}
