package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.data.AskTarget
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ListeningOverlayTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun showsLabelHintAndPartial() {
        rule.setContent { GlassTheme(reduceMotion = true, arabic = false) { ListeningOverlay(ListeningState.Listening("set an alarm")) } }
        rule.onNodeWithText("CLAUDE · LISTENING").assertIsDisplayed()
        rule.onNodeWithText("Release to send · slide down to cancel").assertIsDisplayed()
        rule.onNodeWithText("“set an alarm”").assertIsDisplayed()
    }

    @Test
    fun finishingShowsGotIt() {
        rule.setContent { GlassTheme(reduceMotion = true, arabic = false) { ListeningOverlay(ListeningState.Finishing) } }
        rule.onNodeWithText("Got it…").assertIsDisplayed()
    }

    @Test
    fun scrimSwallowsTapsOnWhatIsUnderneath() {
        var clicks = 0
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { clicks++ }.testTag("under"))
                    ListeningOverlay(ListeningState.Listening(""))
                }
            }
        }
        rule.onNodeWithTag("under").performClick()
        assertEquals(0, clicks)
    }

    // The pick row -------------------------------------------------------------------------

    private fun picker(highlighted: Int) = TargetPicker(
        listOf(
            PickerChip(AskTarget.ChatGpt, isDefault = false),
            PickerChip(AskTarget.MausBot, isDefault = false),
            PickerChip(AskTarget.ClaudeApp, isDefault = true),
        ),
        highlighted,
    )

    @Test
    fun chipsRenderWithLabelsAndAtLeast48dp() {
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) { ListeningOverlay(ListeningState.Listening("hi"), picker = picker(2)) }
        }
        rule.onNodeWithText("ChatGPT").assertIsDisplayed()
        rule.onNodeWithText("MausBot").assertIsDisplayed()
        rule.onNodeWithText("Claude").assertIsDisplayed()
        for (target in listOf(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.ClaudeApp)) {
            rule.onNodeWithTag(targetChipTag(target)).assertHeightIsAtLeast(48.dp)
        }
        // The transcript is still there, and the row did not replace it.
        rule.onNodeWithText("“hi”").assertIsDisplayed()
    }

    @Test
    fun theHighlightedChipFollowsTheHoveredIndex() {
        var index by mutableIntStateOf(2)
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) { ListeningOverlay(ListeningState.Listening(""), picker = picker(index)) }
        }
        rule.onNodeWithTag(targetChipTag(AskTarget.ClaudeApp)).assertIsSelected()
        rule.onNodeWithTag(targetChipTag(AskTarget.ChatGpt)).assertIsNotSelected()
        index = 0
        rule.waitForIdle()
        rule.onNodeWithTag(targetChipTag(AskTarget.ChatGpt)).assertIsSelected()
        rule.onNodeWithTag(targetChipTag(AskTarget.ClaudeApp)).assertIsNotSelected()
    }

    @Test
    fun chipsReportTheirBounds() {
        val bounds = mutableMapOf<AskTarget, androidx.compose.ui.geometry.Rect>()
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                ListeningOverlay(ListeningState.Listening(""), picker = picker(2), onChipBounds = { t, r -> bounds[t] = r })
            }
        }
        rule.waitForIdle()
        assertEquals(setOf(AskTarget.ChatGpt, AskTarget.MausBot, AskTarget.ClaudeApp), bounds.keys)
        assertTrue(bounds.values.all { it.width > 0f && it.height > 0f })
    }

    @Test
    fun noChipsOnceTheHoldIsReleased() {
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) { ListeningOverlay(ListeningState.Finishing, picker = picker(2)) }
        }
        rule.onNodeWithTag(targetChipTag(AskTarget.ChatGpt)).assertDoesNotExist()
    }
}
