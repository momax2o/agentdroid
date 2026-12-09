package com.mohabfawzy.agentdroid.ui.home

import com.mohabfawzy.agentdroid.data.PageKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ShowRequestedArtifactTest {

    @Test
    fun aRequestClosesSearchBeforeOpeningTheArtifactsPage() = runTest {
        val calls = mutableListOf<String>()
        showRequestedArtifact(
            requested = "a",
            closeSearch = { calls += "closeSearch" },
            openPage = { calls += "openPage:$it" },
        )
        assertEquals(listOf("closeSearch", "openPage:${PageKind.Artifacts}"), calls)
    }

    @Test
    fun noRequestDoesNothing() = runTest {
        val calls = mutableListOf<String>()
        showRequestedArtifact(
            requested = null,
            closeSearch = { calls += "closeSearch" },
            openPage = { calls += "openPage:$it" },
        )
        assertEquals(emptyList<String>(), calls)
    }
}
