package com.mohabfawzy.agentdroid.home.duet

import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.home.seams.WaitingOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuetWaitingTest {
    private fun snap(vararg sessions: com.mohabfawzy.agentdroid.duet.DuetSession) =
        DuetWaiting.snapshot(DuetUiState.Live(sessions.toList()), "Duet", "Claude")

    @Test
    fun onlyNeedsYouSessionsBecomeItems() {
        val s = snap(
            session(id = "a", needsYou = true),
            session(id = "b", needsYou = false, hasNewReply = true),
            session(id = "c", needsYou = false, hasNewReply = false),
            session(id = "d", needsYou = true),
        )
        assertEquals(listOf("duet:a", "duet:d"), s.items.map { it.id })
    }

    @Test
    fun itemCarriesTitleAndLastClaudeMessage() {
        val s = snap(
            session(
                id = "a",
                title = "Checkout fix",
                messages = listOf(claude("Old", 1), owner("Mine", 2), claude("Which branch?", 3)),
            ),
        )
        val item = s.items.single()
        assertEquals("Checkout fix", item.title)
        assertEquals("Which branch?", item.subtitle)
        assertEquals(WaitingOrigin.Duet, item.origin)
        assertEquals("Duet", item.sourceLabel)
    }

    @Test
    fun fallbackTitleWhenMissing() {
        assertEquals("Claude", snap(session(title = null)).items.single().title)
    }

    @Test
    fun accessOffIsEmpty() {
        val s = DuetWaiting.snapshot(DuetUiState.AccessOff, "Duet", "Claude")
        assertTrue(s.items.isEmpty())
        assertNull(s.staleSinceMillis)
    }

    @Test
    fun neverStale() {
        assertNull(snap(session()).staleSinceMillis)
        assertNull(snap().staleSinceMillis)
    }

    @Test
    fun idRoundTrips() {
        assertEquals("abc", DuetWaiting.sessionIdOf("duet:abc"))
        assertNull(DuetWaiting.sessionIdOf(null))
        assertNull(DuetWaiting.sessionIdOf("agent:x"))
        assertEquals("abc", DuetWaiting.sessionIdOf(DuetWaiting.ID_PREFIX + "abc"))
    }
}
