package com.mohabfawzy.agentdroid.home.pages

import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef

object PageSet {
    /**
     * The pages the pager shows, in order. Hidden pages go, except the Home page,
     * which can't be hidden. With AI off, Agents goes, and Artifacts too unless
     * something is pinned. Never empty: Today is the last resort.
     */
    fun visible(settings: HomeSettings, hasPinnedArtifacts: Boolean): List<PageRef> {
        val shown = settings.pages.filter { page ->
            if (page in settings.hiddenPages && page != settings.homePage) return@filter false
            when {
                settings.aiEnabled -> true
                page.kind == PageKind.Agents -> false
                page.kind == PageKind.Artifacts -> hasPinnedArtifacts
                else -> true
            }
        }
        return shown.ifEmpty { listOf(PageRef(PageKind.Today)) }
    }

    /** Where the pager starts: the Home page, else Today, else the first page. */
    fun homeIndex(visible: List<PageRef>, settings: HomeSettings): Int {
        val home = visible.indexOf(settings.homePage)
        if (home >= 0) return home
        val today = visible.indexOfFirst { it.kind == PageKind.Today }
        return if (today >= 0) today else 0
    }

    /** How many Your apps pages exist (hidden ones count). At least 1: page 0 always exists. */
    fun appsPageCount(settings: HomeSettings): Int =
        settings.pages.count { it.kind == PageKind.Apps }.coerceAtLeast(1)
}
