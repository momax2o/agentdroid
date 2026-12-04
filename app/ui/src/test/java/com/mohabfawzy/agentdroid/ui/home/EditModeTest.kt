package com.mohabfawzy.agentdroid.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.ui.EditBottomBarTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class EditModeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var locks = 0
    private var unlocks = 0
    private lateinit var edit: EditModeController

    /** The real host around one page that enters edit mode on a long press, as Home's pages do. */
    private fun showHost(onWidgets: () -> Unit = {}) {
        rule.setContent {
            val scope = rememberCoroutineScope()
            edit = remember { EditModeController(scope, lock = { locks++ }, unlock = { unlocks++ }) }
            GlassTheme(reduceMotion = true) {
                EditModeHost(edit, onWidgets = onWidgets) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("page")
                            .homeEmptySpaceGestures(
                                isEmptyAt = { true },
                                onLongPress = edit::enter,
                                onDoubleTap = {},
                                onTap = {},
                            ),
                    )
                }
            }
        }
    }

    private val chrome = listOf("EDITING HOME", "Done", "Wallpaper", "Widgets", "Pages", "Settings", "Tap a dock icon to replace it")

    @Test
    fun longPressShowsEditChrome() {
        showHost()
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
        val fullWidth = rule.onNodeWithTag("page").getBoundsInRoot().width
        assertEquals(360f, fullWidth.value, 0.5f)

        rule.onNodeWithTag("page").performTouchInput { longClick(center) }
        rule.waitForIdle()

        assertTrue(edit.active)
        assertEquals("the scaffold was locked once", 1, locks)
        for (text in chrome) rule.onNodeWithText(text).assertIsDisplayed()
        // The pager is scaled to 0.86, drawn smaller than its layout.
        val scaled = rule.onNodeWithTag("page").getBoundsInRoot().width
        assertEquals(360f * 0.86f, scaled.value, 1f)
    }

    @Test
    fun doneLeavesEditMode() {
        showHost()
        rule.runOnIdle { edit.enter() }
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()
        assertFalse(edit.active)
        assertEquals("the scaffold was unlocked once", 1, unlocks)
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
        assertEquals(360f, rule.onNodeWithTag("page").getBoundsInRoot().width.value, 0.5f)
    }

    @Test
    fun backLeavesEditMode() {
        showHost()
        rule.runOnIdle { edit.enter() }
        rule.waitForIdle()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertFalse(edit.active)
        assertEquals("the scaffold was unlocked once", 1, unlocks)
        for (text in chrome) rule.onAllNodesWithText(text).assertCountEquals(0)
    }

    /** The bottom bar's buttons are 6b's seams: each calls its lambda and nothing else. */
    @Test
    fun widgetsButtonCallsItsSeam() {
        var widgets = 0
        showHost(onWidgets = { widgets++ })
        rule.runOnIdle { edit.enter() }
        rule.onNodeWithText("Widgets").performClick()
        assertEquals(1, widgets)
        rule.onNodeWithTag(EditBottomBarTag).assertIsDisplayed()
        assertTrue("still editing", edit.active)
    }
}
