package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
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
}
