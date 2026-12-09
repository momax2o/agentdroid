package com.mohabfawzy.agentdroid.ui.duet

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.mohabfawzy.agentdroid.duet.ReplyResult
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.duet.duetRowTag
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import com.mohabfawzy.agentdroid.home.ui.UndoToastTag
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import com.mohabfawzy.agentdroid.ui.home.UndoHost
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.mohabfawzy.agentdroid.home.R as HomeR

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class DuetSheetHostTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val fake = FakeDuetSource(DuetUiState.Live(listOf(testSession("s1"))))
    private val controller = DuetSheetController()
    private val clock = 1_000L
    private var keyguardLocked = false
    private val queue = UndoQueue(
        now = { clock },
        canCommit = { owner.registry.currentState.isAtLeast(Lifecycle.State.RESUMED) && !keyguardLocked },
    )
    private val lockLog = mutableListOf<Boolean>()

    private class TestOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private val owner = TestOwner().apply { registry.currentState = Lifecycle.State.RESUMED }

    private fun show(withToast: Boolean = false, locked: Boolean = false, blocked: Boolean = false) {
        keyguardLocked = locked
        rule.setContent { Content(withToast, blocked) }
    }

    @androidx.compose.runtime.Composable
    private fun Content(withToast: Boolean, blocked: Boolean, ctl: DuetSheetController = controller) {
        run {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                GlassTheme(reduceMotion = true) {
                    Box(Modifier.fillMaxSize()) {
                        DuetSheetHostContent(
                            controller = ctl,
                            source = fake,
                            queue = queue,
                            timeoutMillis = 5_000L,
                            setScaffoldLocked = { lockLog += it },
                            isKeyguardLocked = { keyguardLocked },
                            blocked = blocked,
                        )
                        if (withToast) UndoHost(bottomClearance = androidx.compose.ui.unit.Dp(0f), queue = queue, now = { clock })
                    }
                }
            }
        }
    }

    private fun text(id: Int) = rule.activity.getString(id)

    private fun typeAndSend(message: String) {
        rule.onNode(hasSetTextAction()).performTextInput(message)
        rule.onNodeWithContentDescription(text(HomeR.string.duet_send)).performClick()
        rule.waitForIdle()
    }

    private fun expireHold() {
        val id = queue.current.value!!.id
        runBlocking { queue.expire(id) }
        rule.waitForIdle()
    }

    @Test
    fun listShowsWhenRequested() {
        show()
        rule.runOnUiThread { controller.showList() }
        rule.onNodeWithTag(duetRowTag("s1")).assertIsDisplayed()
    }

    @Test
    fun nothingShowsUntilRequested() {
        show()
        rule.onAllNodesWithTag(duetRowTag("s1")).assertCountEquals(0)
    }

    @Test
    fun refreshesAccessOnResume() {
        show()
        rule.waitForIdle()
        assertTrue(fake.refreshes >= 1)
    }

    @Test
    fun sendIsHeldThenReplies() {
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        assertTrue(fake.replies.isEmpty())
        expireHold()
        assertEquals(listOf("s1" to "Ship it"), fake.replies)
    }

    @Test
    fun undoRestoresDraftAndSendsNothing() {
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        rule.runOnUiThread { queue.undo(queue.current.value!!.id) }
        rule.waitForIdle()
        rule.onNodeWithText("Ship it").assertIsDisplayed()
        assertTrue(fake.replies.isEmpty())
    }

    @Test
    fun goneWhenSessionVanishedShowsNoticeOnList() {
        fake.result = ReplyResult.Gone
        // Like the real store: the notification going away drops the session.
        fake.beforeResult = { fake.flow.value = DuetUiState.Live(emptyList()) }
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        expireHold()
        assertTrue(fake.replies.isEmpty())
        rule.onNodeWithText(text(HomeR.string.duet_nothing_waiting)).assertIsDisplayed()
        rule.onNodeWithText(text(HomeR.string.duet_reply_gone)).assertIsDisplayed()
        // The unsent text is kept for when the session returns.
        rule.runOnUiThread { fake.flow.value = DuetUiState.Live(listOf(testSession("s1"))) }
        rule.onNodeWithText("Ship it").assertIsDisplayed()
    }

    @Test
    fun goneWithSheetClosedOpensListWithNotice() {
        fake.result = ReplyResult.Gone
        fake.beforeResult = { fake.flow.value = DuetUiState.Live(emptyList()) }
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        rule.runOnUiThread { controller.close() }
        rule.waitForIdle()
        expireHold()
        assertEquals(DuetSheetRequest.List, controller.request.value)
        rule.onNodeWithText(text(HomeR.string.duet_reply_gone)).assertIsDisplayed()
    }

    @Test
    fun doesNotOpenInEditMode() {
        show(blocked = true)
        rule.runOnUiThread { controller.showList() }
        rule.waitForIdle()
        rule.onAllNodesWithTag(duetRowTag("s1")).assertCountEquals(0)
        assertTrue(lockLog.isEmpty())
        assertEquals(null, controller.request.value)
    }

    @Test
    fun restoredLockIsReleasedWhenTheSheetIsGone() {
        val tester = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
        val fresh = DuetSheetController()
        var useFresh = false
        tester.setContent { Content(withToast = false, blocked = false, ctl = if (useFresh) fresh else controller) }
        rule.runOnUiThread { controller.showList() }
        rule.waitForIdle()
        assertEquals(listOf(true), lockLog)
        // A new process has an empty controller.
        useFresh = true
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        // The disposal of the old composition unlocks once; the restored flag unlocks again.
        assertEquals(listOf(true, false, false), lockLog)
    }

    @Test
    fun failedKeepsTheDraftAndShowsTheLine() {
        fake.result = ReplyResult.Failed
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        expireHold()
        rule.onNodeWithText(text(HomeR.string.duet_reply_failed)).assertIsDisplayed()
        rule.onNodeWithText("Ship it").assertIsDisplayed()
    }

    @Test
    fun heldReplyIsDroppedWhenNotResumed() {
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED }
        expireHold()
        assertTrue(fake.replies.isEmpty())
        rule.onNodeWithText(text(HomeR.string.duet_reply_not_sent)).assertIsDisplayed()
        rule.onNodeWithText("Ship it").assertIsDisplayed()
    }

    @Test
    fun heldReplyIsDroppedWhenTheKeyguardIsLocked() {
        show(locked = true)
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        expireHold()
        assertTrue(fake.replies.isEmpty())
        rule.onNodeWithText(text(HomeR.string.duet_reply_not_sent)).assertIsDisplayed()
    }

    @Test
    fun vanishedSessionFallsBackToList() {
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.runOnUiThread { fake.flow.value = DuetUiState.Live(emptyList()) }
        rule.onNodeWithText(text(HomeR.string.duet_nothing_waiting)).assertIsDisplayed()
    }

    @Test
    fun backFromThreadReturnsToListWhenOpenedFromList() {
        show()
        rule.runOnUiThread { controller.showList() }
        rule.onNodeWithTag(duetRowTag("s1")).performClick()
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(DuetSheetRequest.List, controller.request.value)
    }

    @Test
    fun backClosesWhenOpenedDirectly() {
        show()
        rule.runOnUiThread { controller.showSession("s1") }
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(null, controller.request.value)
    }

    @Test
    fun scaffoldLockedWhileOpen() {
        show()
        rule.runOnUiThread { controller.showList() }
        rule.waitForIdle()
        assertEquals(listOf(true), lockLog)
        rule.runOnUiThread { controller.close() }
        rule.waitForIdle()
        assertEquals(listOf(true, false), lockLog)
    }

    @Test
    fun undoToastShowsAboveOpenSheet() {
        show(withToast = true)
        rule.runOnUiThread { controller.showSession("s1") }
        typeAndSend("Ship it")
        rule.onNodeWithTag(UndoToastTag).assertIsDisplayed()
        rule.onNodeWithText(text(HomeR.string.home_undo)).performClick()
        rule.waitForIdle()
        assertTrue(fake.replies.isEmpty())
        rule.onNodeWithText("Ship it").assertIsDisplayed()
    }
}
