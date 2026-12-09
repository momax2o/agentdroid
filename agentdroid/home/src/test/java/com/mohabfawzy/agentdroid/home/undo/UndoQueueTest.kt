package com.mohabfawzy.agentdroid.home.undo

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoQueueTest {
    private var clock = 1_000L
    private val log = mutableListOf<String>()
    private fun queue(canCommit: () -> Boolean = { true }) = UndoQueue({ clock }, canCommit)

    @Test
    fun offerPublishesPendingWithExpiry() = runBlocking {
        val q = queue()
        val id = q.offer("Maps removed", 5_000, setOf("k1")) { log += "c1" }
        val p = q.current.value
        assertNotNull(p)
        assertEquals(id, p!!.id)
        assertEquals("Maps removed", p.label)
        assertEquals(6_000L, p.expiresAtMillis)
        assertEquals(setOf("k1"), p.hiddenKeys)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun undoNeverCommits() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, setOf("k")) { log += "committed" }
        q.undo(id)
        assertNull(q.current.value)
        q.expire(id) // a late expiry for the dropped offer does nothing
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun undoOfAnotherIdKeepsTheCurrentOffer() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, emptySet()) { log += "committed" }
        q.undo(id + 100)
        assertEquals(id, q.current.value?.id)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun expireCommitsOnce() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, emptySet()) { log += "committed" }
        q.expire(id)
        assertEquals(listOf("committed"), log)
        assertNull(q.current.value)
        q.expire(id)
        assertEquals(listOf("committed"), log)
    }

    @Test
    fun expireOfAStaleIdDoesNotCommitTheCurrentOffer() = runBlocking {
        val q = queue()
        val first = q.offer("one", 5_000, emptySet()) { log += "c1" }
        val second = q.offer("two", 5_000, emptySet()) { log += "c2" }
        assertEquals(listOf("c1"), log)
        q.expire(first)
        assertEquals(listOf("c1"), log)
        assertEquals(second, q.current.value?.id)
    }

    @Test
    fun secondOfferCommitsFirst() = runBlocking {
        val q = queue()
        val first = q.offer("one", 5_000, setOf("a")) { log += "c1" }
        val second = q.offer("two", 5_000, setOf("b")) { log += "c2" }
        assertEquals(listOf("c1"), log)
        assertNotEquals(first, second)
        assertEquals(second, q.current.value?.id)
        assertEquals(setOf("b"), q.current.value?.hiddenKeys)
        q.expire(second)
        assertEquals(listOf("c1", "c2"), log)
    }

    @Test
    fun heldSendIsDroppedWhenCommitRefused() = runBlocking {
        var allowed = true
        val q = queue(canCommit = { allowed })
        val id = q.offer("Sending", 5_000, emptySet()) { log += "sent" }
        allowed = false // Home left the screen, or the phone locked, during the hold
        q.expire(id)
        assertEquals("a refused commit must not run", emptyList<String>(), log)
        assertNull("it is gone, as if Undo was pressed", q.current.value)
        allowed = true
        q.expire(id)
        assertEquals("and it never comes back", emptyList<String>(), log)
    }

    @Test
    fun commitIsCheckedWhenThePreviousOfferIsDisplacedToo() = runBlocking {
        var allowed = false
        val q = queue(canCommit = { allowed })
        q.offer("one", 5_000, emptySet()) { log += "c1" }
        val second = q.offer("two", 5_000, emptySet()) { log += "c2" } // displaces "one" while refused
        assertEquals("the displaced offer is dropped, not committed", emptyList<String>(), log)
        allowed = true
        q.expire(second)
        assertEquals(listOf("c2"), log)
    }

    @Test
    fun commitIsAllowedWhenThePolicySaysYes() = runBlocking {
        val q = queue(canCommit = { true })
        val id = q.offer("x", 5_000, emptySet()) { log += "committed" }
        q.expire(id)
        assertEquals(listOf("committed"), log)
    }

    @Test
    fun timeoutNeverBelowFiveSeconds() {
        assertEquals(5_000L, undoTimeoutMillis(3_000))
        assertEquals(9_000L, undoTimeoutMillis(9_000))
        assertEquals(5_000L, undoTimeoutMillis(5_000))
        assertEquals(5_000L, undoTimeoutMillis(0))
    }

    // --- I1: keys stay hidden until the commit has returned ---

    @Test
    fun keysStayHiddenUntilTheExpiryCommitReturns() = runBlocking {
        val q = queue()
        val gate = CompletableDeferred<Unit>()
        val id = q.offer("Maps removed", 5_000, setOf("k1")) { gate.await(); log += "c1" }
        assertEquals(setOf("k1"), q.hiddenKeys.value)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { q.expire(id) }
        // The commit is running (held open): the toast is gone, the item must stay hidden.
        assertNull(q.current.value)
        assertEquals("hidden while the commit is in flight", setOf("k1"), q.hiddenKeys.value)
        gate.complete(Unit)
        job.join()
        assertEquals(listOf("c1"), log)
        assertEquals("shown by the layout from here", emptySet<String>(), q.hiddenKeys.value)
    }

    @Test
    fun displacedOfferKeysStayHiddenUntilItsCommitReturns() = runBlocking {
        val q = queue()
        val gate = CompletableDeferred<Unit>()
        q.offer("one", 5_000, setOf("a")) { gate.await(); log += "c1" }
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            q.offer("two", 5_000, setOf("b")) { log += "c2" }
        }
        // "two" is held; "one" is being committed and must not flash back meanwhile.
        assertEquals(setOf("b"), q.current.value?.hiddenKeys)
        assertEquals(setOf("a", "b"), q.hiddenKeys.value)
        gate.complete(Unit)
        job.join()
        assertEquals(listOf("c1"), log)
        assertEquals(setOf("b"), q.hiddenKeys.value)
    }

    @Test
    fun undoShowsTheItemAgainAtOnce() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, setOf("k")) { log += "committed" }
        q.undo(id)
        assertEquals(emptySet<String>(), q.hiddenKeys.value)
    }

    @Test
    fun aDroppedOfferShowsTheItemAgainAtOnce() = runBlocking {
        val q = queue(canCommit = { false })
        val id = q.offer("Sending", 5_000, setOf("k")) { log += "sent" }
        q.expire(id)
        assertEquals(emptyList<String>(), log)
        assertEquals(emptySet<String>(), q.hiddenKeys.value)
    }

    @Test
    fun aFailedCommitStillReleasesItsKeys() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, setOf("k")) { error("disk full") }
        val failure = runCatching { q.expire(id) }.exceptionOrNull()
        assertNotNull(failure)
        assertEquals(emptySet<String>(), q.hiddenKeys.value)
    }

    // --- M2: what an offer does when Home has been left ---

    @Test
    fun dropOnLeaveIsTheDefault() = runBlocking {
        val q = queue(canCommit = { false })
        val id = q.offer("Sending", 5_000, emptySet()) { log += "sent" }
        q.expire(id)
        assertEquals("the default keeps held sends from going out unseen", emptyList<String>(), log)
    }

    @Test
    fun dropOnLeaveDropsOnExpiryAndOnDisplacement() = runBlocking {
        var allowed = true
        val q = queue(canCommit = { allowed })
        q.offer("one", 5_000, setOf("a"), UndoQueue.OnLeave.Drop) { log += "c1" }
        allowed = false
        val second = q.offer("two", 5_000, setOf("b"), UndoQueue.OnLeave.Drop) { log += "c2" }
        q.expire(second)
        assertEquals(emptyList<String>(), log)
        assertEquals(emptySet<String>(), q.hiddenKeys.value)
    }

    @Test
    fun commitOnLeaveCommitsOnExpiryWhileHomeIsLeft() = runBlocking {
        val q = queue(canCommit = { false }) // Home paused, or the phone locked
        val id = q.offer("Maps removed", 5_000, setOf("k"), UndoQueue.OnLeave.Commit) { log += "removed" }
        q.expire(id)
        assertEquals("a removal is not brought back by leaving Home", listOf("removed"), log)
        assertNull(q.current.value)
        assertEquals(emptySet<String>(), q.hiddenKeys.value)
    }

    @Test
    fun commitOnLeaveCommitsWhenDisplacedWhileHomeIsLeft() = runBlocking {
        val q = queue(canCommit = { false })
        q.offer("one", 5_000, setOf("a"), UndoQueue.OnLeave.Commit) { log += "c1" }
        q.offer("two", 5_000, setOf("b")) { log += "c2" }
        assertEquals(listOf("c1"), log)
    }

    @Test
    fun commitOnLeaveCanStillBeUndone() = runBlocking {
        val q = queue(canCommit = { false })
        val id = q.offer("x", 5_000, setOf("k"), UndoQueue.OnLeave.Commit) { log += "committed" }
        q.undo(id)
        q.expire(id)
        assertEquals(emptyList<String>(), log)
        assertTrue(q.hiddenKeys.value.isEmpty())
    }

    @Test
    fun undoRunsOnUndoOnce() = runBlocking {
        val q = queue()
        val id = q.offer("x", 5_000, setOf("k"), onUndo = { log += "undone" }) { log += "committed" }
        q.undo(id)
        q.undo(id)
        q.expire(id)
        assertEquals(listOf("undone"), log)
    }

    @Test
    fun committedOfferNeverRunsOnUndo() = runBlocking {
        val q = queue()
        val first = q.offer("one", 5_000, setOf("a"), onUndo = { log += "undone1" }) { log += "c1" }
        q.expire(first)
        q.undo(first) // late: already committed
        q.offer("two", 5_000, setOf("b"), onUndo = { log += "undone2" }) { log += "c2" }
        q.offer("three", 5_000, setOf("c")) { log += "c3" } // displaces "two": commits it, never undoes it
        assertEquals(listOf("c1", "c2"), log)
    }

    @Test
    fun droppedOnExpiryRunsOnUndoOnce() = runBlocking {
        val q = queue(canCommit = { false })
        val id = q.offer("x", 5_000, setOf("k"), onUndo = { log += "undone" }) { log += "committed" }
        q.expire(id)
        q.undo(id)
        assertEquals(listOf("undone"), log)
    }

    @Test
    fun droppedByDisplacementRunsOnUndoOnce() = runBlocking {
        val q = queue(canCommit = { false })
        q.offer("one", 5_000, setOf("a"), onUndo = { log += "undone1" }) { log += "c1" }
        q.offer("two", 5_000, setOf("b"), onUndo = { log += "undone2" }) { log += "c2" }
        assertEquals(listOf("undone1"), log)
    }
}
