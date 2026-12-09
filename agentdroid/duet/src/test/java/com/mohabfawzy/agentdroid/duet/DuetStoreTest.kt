package com.mohabfawzy.agentdroid.duet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuetStoreTest {

    private fun claude(text: String, at: Long) = Triple<String?, String, Long>("Claude", text, at)
    private fun you(text: String, at: Long) = Triple<String?, String, Long>(null, text, at)

    private fun store(vararg sbns: android.service.notification.StatusBarNotification) =
        DuetStore().also { s -> sbns.forEach { s.onPosted(it) } }

    private fun DuetStore.only() = state.value.sessions.single()

    @Test
    fun postedThenRemoved() {
        val sbn = duetSbn(shortcutId = "a")
        val store = store(sbn)
        assertEquals(1, store.state.value.sessions.size)
        store.onRemoved(sbn)
        assertTrue(store.state.value.sessions.isEmpty())
    }

    @Test
    fun repostReplacesSameKey() {
        val store = store(duetSbn(id = 1, messages = listOf(claude("one", 10))))
        store.onPosted(
            duetSbn(id = 1, messages = listOf(claude("one", 10), you("two", 20), claude("three", 30)))
        )
        assertEquals(1, store.state.value.sessions.size)
        assertEquals(3, store.only().messages.size)
    }

    @Test
    fun connectedReplacesEverything() {
        val store = store(duetSbn(id = 1, shortcutId = "old"))
        assertFalse(store.state.value.listenerConnected)
        store.onConnected(listOf(duetSbn(id = 2, shortcutId = "new"), duetSbn(id = 3, pkg = "x.y")))
        assertTrue(store.state.value.listenerConnected)
        assertEquals(1, store.state.value.sessions.size)
        assertNull(store.replyTarget(DuetSessionKey.of(duetSbn(id = 1, shortcutId = "old"))))
        assertNotNull(store.replyTarget(DuetSessionKey.of(duetSbn(id = 2, shortcutId = "new"))))
    }

    @Test
    fun disconnectClearsEverything() {
        val sbn = duetSbn(contentIntent = contentIntent())
        val id = DuetSessionKey.of(sbn)
        val store = DuetStore()
        store.onConnected(listOf(sbn))
        assertNotNull(store.openIntent(id))
        store.onDisconnected()
        assertTrue(store.state.value.sessions.isEmpty())
        assertFalse(store.state.value.listenerConnected)
        assertNull(store.replyTarget(id))
        assertNull(store.openIntent(id))
    }

    @Test
    fun otherPackagesNeverEnterTheStore() {
        val store = store(duetSbn(pkg = "com.example.chat"))
        store.onConnected(listOf(duetSbn(pkg = "com.example.chat")))
        assertTrue(store.state.value.sessions.isEmpty())
    }

    @Test
    fun needsYouWhenClaudeSpokeLast() {
        // R5, now the neutral "new reply" flag.
        val store = store(duetSbn(messages = listOf(you("go", 5), claude("Draft ready", 10))))
        assertTrue(store.only().hasNewReply)
    }

    @Test
    fun notWaitingWhenOwnerSpokeLast() {
        val store = store(duetSbn(messages = listOf(claude("Draft ready?", 10), you("ok", 20))))
        assertFalse(store.only().hasNewReply)
        assertFalse(store.only().needsYou)
    }

    @Test
    fun repostWithRemoteInputHistoryIsNotWaiting() {
        val store = store(duetSbn(messages = listOf(claude("Draft ready?", 10))))
        assertTrue(store.only().hasNewReply)
        store.onPosted(
            duetSbn(postTime = 60, messages = listOf(claude("Draft ready?", 10)), history = listOf("ok"))
        )
        assertFalse(store.only().hasNewReply)
        assertFalse(store.only().needsYou)
    }

    @Test
    fun markRepliedClearsNeedsYou() {
        val sbn = duetSbn(messages = listOf(claude("Ship it?", 10)))
        val store = store(sbn)
        assertTrue(store.only().needsYou)
        store.markReplied(DuetSessionKey.of(sbn), 50)
        assertFalse(store.only().hasNewReply)
        assertFalse(store.only().needsYou)
    }

    @Test
    fun repostAfterReplyWithSameMessagesStaysReplied() {
        val sbn = duetSbn(messages = listOf(claude("Ship it?", 10)))
        val store = store(sbn)
        store.markReplied(DuetSessionKey.of(sbn), 50)
        store.onPosted(duetSbn(postTime = 60, messages = listOf(claude("Ship it?", 10))))
        assertFalse(store.only().hasNewReply)
        assertFalse(store.only().needsYou)
    }

    @Test
    fun newClaudeMessageAfterReplyNeedsYouAgain() {
        val sbn = duetSbn(messages = listOf(claude("Ship it?", 10)))
        val store = store(sbn)
        store.markReplied(DuetSessionKey.of(sbn), 50)
        store.onPosted(
            duetSbn(postTime = 70, messages = listOf(claude("Ship it?", 10), claude("Really?", 70)))
        )
        assertTrue(store.only().hasNewReply)
        assertTrue(store.only().needsYou)
    }

    @Test
    fun newClaudeMessageWithOlderStampStillNeedsYou() {
        // F9: Duet's stamp can be behind the phone's clock; a different message still counts.
        val sbn = duetSbn(messages = listOf(claude("Ship it?", 10)))
        val store = store(sbn)
        store.markReplied(DuetSessionKey.of(sbn), 500)
        store.onPosted(
            duetSbn(postTime = 600, messages = listOf(claude("Ship it?", 10), claude("Really?", 30)))
        )
        assertTrue(store.only().hasNewReply)
        assertTrue(store.only().needsYou)
    }

    @Test
    fun unstyledRepostAfterReplyComparesTextOnly() {
        // F9: the unstyled stamp is the notification's own time and moves on each repost.
        val first = duetSbn(styled = false, postTime = 10, messages = listOf(claude("Hi?", 0)))
        val store = store(first)
        store.markReplied(DuetSessionKey.of(first), 20)
        store.onPosted(duetSbn(styled = false, postTime = 90, messages = listOf(claude("Hi?", 0))))
        assertFalse(store.only().hasNewReply)
        store.onPosted(duetSbn(styled = false, postTime = 95, messages = listOf(claude("Hi again?", 0))))
        assertTrue(store.only().hasNewReply)
    }

    @Test
    fun plainReplyIsNewButNotWaiting() {
        val store = store(duetSbn(messages = listOf(claude("Draft ready.", 10))))
        assertTrue(store.only().hasNewReply)
        assertFalse(store.only().needsYou)
        assertEquals(0, store.state.value.needsYouCount)
    }

    @Test
    fun questionMarkReplyNeedsYou() {
        val store = store(duetSbn(messages = listOf(claude("Shall I push it?  ", 10))))
        assertTrue(store.only().needsYou)
        assertEquals(1, store.state.value.needsYouCount)
    }

    @Test
    fun arabicQuestionMarkNeedsYou() {
        val store = store(duetSbn(messages = listOf(claude("هل أرسل التعديل؟", 10))))
        assertTrue(store.only().needsYou)
    }

    @Test
    fun approvalActionNeedsYou() {
        val store = store(
            duetSbn(messages = listOf(claude("Run the migration.", 10)), otherActions = listOf("Approve", "Deny"))
        )
        assertTrue(store.only().needsYou)
        assertEquals(listOf("Approve", "Deny"), store.only().otherActionTitles)
        assertFalse(store.only().canReply) // F1: approvals are never answered inline
    }

    @Test
    fun ownerLastWithApprovalActionIsNotWaiting() {
        val store = store(
            duetSbn(
                messages = listOf(claude("Run it?", 10), you("yes", 20)),
                otherActions = listOf("Approve"),
            )
        )
        assertFalse(store.only().needsYou)
    }

    @Test
    fun twoNotificationsSameSessionMerge() {
        val store = store(
            duetSbn(id = 1, postTime = 100, shortcutId = "s", messages = listOf(claude("a", 10), claude("b", 20))),
            duetSbn(id = 2, postTime = 200, shortcutId = "s", messages = listOf(claude("b", 20), claude("c", 30))),
        )
        assertEquals(1, store.state.value.sessions.size)
        assertEquals(listOf("a", "b", "c"), store.only().messages.map { it.text })
        assertEquals(200L, store.only().lastPostedAtMillis)
    }

    @Test
    fun canReplyWhenAnyPostHasATargetAndIntentsComeFromTheNewestPost() {
        val older = duetSbn(id = 1, postTime = 100, shortcutId = "s", contentIntent = contentIntent())
        val newer = duetSbn(id = 2, postTime = 200, shortcutId = "s", reply = false, contentIntent = contentIntent())
        val store = store(older, newer)
        val id = DuetSessionKey.of(older)
        assertTrue(store.only().canReply)
        assertNotNull(store.replyTarget(id))
        assertEquals(DuetParser.parse(newer)!!.open, store.openIntent(id))
    }

    @Test
    fun needsYouCountCountsSessions() {
        val store = store(
            duetSbn(id = 1, shortcutId = "a", messages = listOf(claude("one?", 10))),
            duetSbn(id = 2, shortcutId = "a", messages = listOf(claude("one?", 10), claude("two?", 20))),
            duetSbn(id = 3, shortcutId = "b", messages = listOf(claude("hello?", 15))),
            duetSbn(id = 4, shortcutId = "c", messages = listOf(claude("x", 1), you("y", 2))),
        )
        assertEquals(3, store.state.value.sessions.size)
        assertEquals(2, store.state.value.needsYouCount)
    }

    @Test
    fun sessionsAreNewestFirst() {
        val store = store(
            duetSbn(id = 1, postTime = 100, shortcutId = "a"),
            duetSbn(id = 2, postTime = 300, shortcutId = "b"),
            duetSbn(id = 3, postTime = 200, shortcutId = "c"),
        )
        assertEquals(listOf(300L, 200L, 100L), store.state.value.sessions.map { it.lastPostedAtMillis })
    }

    @Test
    fun aParserFailureNeverReachesTheCaller() {
        val bad = duetSbn()
        @Suppress("UsePropertyAccessSyntax")
        bad.notification.extras = null
        val store = DuetStore()
        store.onPosted(bad)
        store.onConnected(listOf(bad))
        assertTrue(store.state.value.sessions.isEmpty())
        assertTrue(store.state.value.listenerConnected)
    }
}
