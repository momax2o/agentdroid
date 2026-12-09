package com.mohabfawzy.agentdroid.duet

import android.app.Application
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DuetActionsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val ctx: Context = app

    private fun claude(text: String, at: Long) = Triple<String?, String, Long>("Claude", text, at)

    private fun activityIntent(action: String): PendingIntent =
        PendingIntent.getActivity(
            ctx, 0, Intent(action).setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE
        )

    private fun actions(
        store: DuetStore,
        launch: (String) -> Intent? = { null },
        locked: Boolean = false,
    ) = DuetActions(ctx, store, now = { 5_000L }, launchIntentFor = launch, isLocked = { locked })

    private fun storeWith(vararg sbns: android.service.notification.StatusBarNotification) =
        DuetStore().also { s -> sbns.forEach { s.onPosted(it) } }

    private fun sessionId(store: DuetStore) = store.state.value.sessions.single().id

    private fun sentActions() = shadowOf(app).broadcastIntents.map { it.action }

    @Test
    fun replySendsTextThroughRemoteInput() {
        val store = storeWith(duetSbn())
        val result = actions(store).reply(sessionId(store), "Ship it")
        assertEquals(ReplyResult.Sent, result)
        val last = shadowOf(app).broadcastIntents.last()
        assertEquals("reply", last.action)
        assertEquals("Ship it", RemoteInput.getResultsFromIntent(last)!!.getCharSequence("reply_text"))
    }

    @Test
    fun replyMarksSessionReplied() {
        val store = storeWith(duetSbn(messages = listOf(claude("shall I go on?", 1_000))))
        assertTrue(store.state.value.sessions.single().needsYou)
        actions(store).reply(sessionId(store), "yes")
        assertFalse(store.state.value.sessions.single().needsYou)
    }

    @Test
    fun replyToVanishedSessionIsGone() {
        val sbn = duetSbn()
        val store = storeWith(sbn)
        val id = sessionId(store)
        store.onRemoved(sbn)
        assertEquals(ReplyResult.Gone, actions(store).reply(id, "hi"))
        assertTrue(shadowOf(app).broadcastIntents.isEmpty())
    }

    @Test
    fun cancelledIntentIsGone() {
        val store = storeWith(duetSbn())
        val id = sessionId(store)
        store.replyTarget(id)!!.action.actionIntent.cancel()
        assertEquals(ReplyResult.Gone, actions(store).reply(id, "hi"))
        assertTrue(shadowOf(app).broadcastIntents.isEmpty())
    }

    @Test
    fun blankReplyIsNotSent() {
        val store = storeWith(duetSbn())
        val id = sessionId(store)
        assertEquals(ReplyResult.Failed, actions(store).reply(id, "   "))
        assertEquals(ReplyResult.Failed, actions(store).reply(id, ""))
        assertTrue(shadowOf(app).broadcastIntents.isEmpty())
    }

    @Test
    fun replyIsNotSentWhileTheDeviceIsLocked() {
        val store = storeWith(duetSbn())
        val id = sessionId(store)
        assertEquals(ReplyResult.Failed, actions(store, locked = true).reply(id, "hi"))
        assertTrue(shadowOf(app).broadcastIntents.isEmpty())
        assertTrue(store.state.value.sessions.single().hasNewReply)
    }

    @Test
    fun nonReplyActionsAreNeverFired() {
        // F1: Reply beside Approve and Deny gives no reply target at all, so nothing is sent.
        val mixed = storeWith(duetSbn(otherActions = listOf("Approve", "Deny"), contentIntent = activityIntent("open")))
        val id = sessionId(mixed)
        val a = actions(mixed)
        assertEquals(ReplyResult.Gone, a.reply(id, "ok"))
        a.open(id)
        assertTrue(sentActions().none { it == "other-Approve" || it == "other-Deny" || it == "reply" })

        // A plain Reply with mark-as-read fires only the reply action.
        shadowOf(app).clearBroadcastIntents()
        val plain = storeWith(duetSbn(markAsRead = true))
        assertEquals(ReplyResult.Sent, actions(plain).reply(sessionId(plain), "ok"))
        assertEquals(listOf("reply"), sentActions())
    }

    @Test
    fun openSendsContentIntent() {
        val store = storeWith(duetSbn(contentIntent = activityIntent("duet.open")))
        val launched = actions(store, launch = { Intent("launch") }).open(sessionId(store))
        assertTrue(launched)
        assertEquals("duet.open", shadowOf(app).nextStartedActivity.action)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun openFallsBackToLaunchIntent() {
        val store = storeWith(duetSbn())
        assertTrue(actions(store, launch = { Intent("launch") }).open(sessionId(store)))
        val started = shadowOf(app).nextStartedActivity
        assertEquals("launch", started.action)
        assertTrue((started.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun openFallsBackWhenTheContentIntentIsCancelled() {
        val store = storeWith(duetSbn(contentIntent = activityIntent("duet.open")))
        val id = sessionId(store)
        store.openIntent(id)!!.cancel()
        assertTrue(actions(store, launch = { Intent("launch") }).open(id))
        assertEquals("launch", shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun openIgnoresAContentIntentThatIsNotAnActivity() {
        // F24: a broadcast content intent is never sent from open().
        val store = storeWith(duetSbn(contentIntent = contentIntent()))
        assertTrue(actions(store, launch = { Intent("launch") }).open(sessionId(store)))
        assertTrue(shadowOf(app).broadcastIntents.isEmpty())
        assertEquals("launch", shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun openWithoutASessionGoesStraightToTheLaunchIntent() {
        val store = DuetStore()
        assertTrue(actions(store, launch = { Intent("launch") }).open(null))
        assertNotNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun openWithNothingReturnsFalse() {
        val store = storeWith(duetSbn())
        assertFalse(actions(store).open(sessionId(store)))
        assertFalse(actions(store).open(null))
        assertNull(shadowOf(app).nextStartedActivity)
    }
}
