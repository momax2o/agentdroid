package com.mohabfawzy.agentdroid.home.seams

import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.glass.orb.OrbMode
import com.mohabfawzy.agentdroid.home.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NullSeamsTest {
    @Test
    fun noAgentSourceIsHonest() = runBlocking {
        assertEquals(AgentsState.NotPaired, NoAgentSource.state.first())
        assertFalse(NoAgentSource.canPair)
        assertTrue(NoAgentSource.send("a", "hi").isFailure)
        assertTrue(NoAgentSource.send(null, "hi").isFailure)
        assertTrue(NoAgentSource.stop("a").isFailure)
        assertTrue(NoAgentSource.answerApproval("a", "p", true).isFailure)
        assertNull(NoAgentSource.thread("a").first())
        NoAgentSource.setVisible(true) // harmless
        NoAgentSource.beginPairing()
    }

    @Test
    fun noWaitingSourceIsEmpty() = runBlocking {
        val snap = NoWaitingSource.snapshot.first()
        assertTrue(snap.items.isEmpty())
        assertNull(snap.staleSinceMillis)
        NoWaitingSource.open(null)
        NoWaitingSource.open("x")
    }

    @Test
    fun noArtifactSourceCannotPin() = runBlocking {
        assertFalse(NoArtifactSource.canPin)
        assertTrue(NoArtifactSource.pinned.first().isEmpty())
        NoArtifactSource.unpin("x")
    }

    @Test
    fun searchOrbIsIdle() {
        assertEquals(OrbMode.Idle, SearchOrbController.mode.value)
    }

    @Test
    fun searchOrbOpensSearchWithTheKeyboardOnTapAndHold() {
        val calls = mutableListOf<Pair<String, Boolean>>()
        val actions = object : HomeActions {
            override fun openSearch(query: String, keyboard: Boolean) {
                calls += query to keyboard
            }

            override fun openPage(kind: PageKind) = Unit
        }
        SearchOrbController.onTap(actions)
        SearchOrbController.onHoldStart(actions)
        SearchOrbController.onHoldEnd(cancelled = false)
        assertEquals(listOf("" to true, "" to true), calls)
        assertEquals(R.string.home_orb_search, SearchOrbController.contentDescription)
    }
}
