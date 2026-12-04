package com.mohabfawzy.agentdroid.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.PageKind
import com.mohabfawzy.agentdroid.data.PageRef
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.ui.EditBottomBarTag
import com.mohabfawzy.agentdroid.home.ui.UndoToastTag
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.runBlocking
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Edit mode across recreation (I1) and next to the Undo toast (I2). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class EditModeLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var locked = false
    private lateinit var edit: EditModeController

    /**
     * Edit mode over a fake scaffold lock. [savedLock] mirrors LauncherScaffold, which
     * saves `isLocked`; false mimics a scaffold that came back unlocked.
     */
    private fun StateRestorationTester.showEditable(savedLock: Boolean) {
        setContent {
            val scope = rememberCoroutineScope()
            var lockState by if (savedLock) rememberSaveable { mutableStateOf(false) } else androidx.compose.runtime.remember { mutableStateOf(false) }
            locked = lockState
            edit = rememberEditModeController(
                scope = scope,
                lock = { lockState = true; locked = true },
                unlock = { lockState = false; locked = false },
            )
            GlassTheme(reduceMotion = true) {
                EditModeHost(edit) { Box(Modifier.fillMaxSize().testTag("page")) }
            }
        }
    }

    private fun assertEditing() {
        rule.waitForIdle()
        assertTrue(edit.active)
        assertTrue("scaffold is locked", locked)
        rule.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun recreateThenBackLeaves(savedLock: Boolean) {
        val tester = StateRestorationTester(rule)
        tester.showEditable(savedLock)
        rule.runOnIdle { edit.enter() }
        assertEditing()

        tester.emulateSavedInstanceStateRestore()
        assertEditing()

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(edit.active)
        assertFalse("scaffold is unlocked", locked)
        rule.onAllNodesWithText("Done").assertCountEquals(0)
    }

    @Test
    fun recreationWhileEditingKeepsChromeLockAndBack() = recreateThenBackLeaves(savedLock = true)

    @Test
    fun recreationRelocksWhenScaffoldCameBackUnlocked() = recreateThenBackLeaves(savedLock = false)

    @Test
    fun recreationWhenNotEditingStaysUnlocked() {
        val tester = StateRestorationTester(rule)
        tester.showEditable(savedLock = true)
        rule.waitForIdle()
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertFalse(edit.active)
        assertFalse(locked)
        rule.onAllNodesWithText("Done").assertCountEquals(0)
    }

    @Test
    fun undoToastClearsEditBottomBar() {
        val queue = UndoQueue({ 1_000L })
        val pages = listOf(HomePage(PageRef(PageKind.Today), "Today"))
        rule.setContent {
            val scope = rememberCoroutineScope()
            val ctl = rememberHomePagerController(0) { pages.size }
            edit = rememberEditModeController(scope, {}, {})
            var barHeight by rememberSaveable { mutableStateOf(0f) }
            CompositionLocalProvider(LocalUndoQueue provides queue) {
                GlassTheme(reduceMotion = true) {
                    HomeShell(
                        pages = pages,
                        controller = ctl,
                        insets = PaddingValues(0.dp),
                        onOpenDrawer = {},
                        pageContent = { _, _ -> Box(Modifier.fillMaxSize()) },
                        dock = {},
                        editing = edit.active,
                        pagerHost = { pager, hostInsets, clearance ->
                            EditModeHost(
                                edit,
                                insets = hostInsets,
                                bottomClearance = clearance,
                                onBottomBarHeight = { barHeight = it.value },
                            ) { pager() }
                        },
                        undoHost = { clearance ->
                            UndoHost(undoClearance(edit.active, barHeight.dp, clearance), now = { 1_000L })
                        },
                    )
                }
            }
        }
        runBlocking { queue.offer("Removed", 60_000L, setOf("x")) {} }
        rule.runOnIdle { edit.enter() }
        rule.waitForIdle()

        val toast = rule.onNodeWithTag(UndoToastTag).getBoundsInRoot()
        val bar = rule.onNodeWithTag(EditBottomBarTag).getBoundsInRoot()
        rule.onNodeWithText("Tap a dock icon to replace it").assertIsDisplayed()
        val hint = rule.onNodeWithText("Tap a dock icon to replace it").getBoundsInRoot()
        assertTrue("toast $toast must sit above the bar $bar", toast.bottom <= bar.top)
        assertTrue("toast $toast must sit above the hint $hint", toast.bottom <= hint.top)
    }
}
