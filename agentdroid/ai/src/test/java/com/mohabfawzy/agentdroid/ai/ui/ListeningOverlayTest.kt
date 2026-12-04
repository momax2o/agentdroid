package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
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
}
