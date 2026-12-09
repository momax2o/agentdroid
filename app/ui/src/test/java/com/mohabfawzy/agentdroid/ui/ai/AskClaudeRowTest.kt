package com.mohabfawzy.agentdroid.ui.ai

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohabfawzy.agentdroid.data.AskTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class AskClaudeRowTest {
    @get:Rule
    val rule = createComposeRule()

    // Enter ------------------------------------------------------------------------------

    @Test
    fun enterAskWhenAvailable() {
        // No result to launch: Enter asks.
        assertEquals(EnterAction.Ask, enterAction(askAvailable = true, query = "weather in cairo", launchOnEnter = false, hasResults = false))
        assertEquals(EnterAction.Ask, enterAction(askAvailable = true, query = "weather in cairo", launchOnEnter = true, hasResults = false))
    }

    @Test
    fun enterKeepsLaunchingTheBestMatch() {
        // F16: a result exists, so Enter launches it; the owner taps the Ask row to ask.
        assertEquals(EnterAction.LaunchBest, enterAction(true, "maps", launchOnEnter = true, hasResults = true))
        assertEquals(EnterAction.Nothing, enterAction(true, "maps", launchOnEnter = false, hasResults = true))
    }

    @Test
    fun anyResultListCountsAsResults() {
        val none = emptyList<Any>()
        assertEquals(false, hasAnyResult(none, none, none))
        // A calculator-only (or unit converter, contact, ...) result is still a result.
        assertEquals(true, hasAnyResult(none, none, listOf("2+2=4")))
        assertEquals(true, hasAnyResult(listOf("app"), none))
    }

    @Test
    fun enterDoesNotAskWhenAnyResultExists() {
        val calculatorOnly = hasAnyResult(emptyList<Any>(), listOf("12*3=36"))
        assertEquals(EnterAction.Nothing, enterAction(true, "12*3", launchOnEnter = false, hasResults = calculatorOnly))
        assertEquals(EnterAction.LaunchBest, enterAction(true, "12*3", launchOnEnter = true, hasResults = calculatorOnly))
        val noResults = hasAnyResult(emptyList<Any>(), emptyList<Any>())
        assertEquals(EnterAction.Ask, enterAction(true, "zzz", launchOnEnter = false, hasResults = noResults))
    }

    @Test
    fun enterLaunchesWhenAiOff() {
        assertEquals(EnterAction.LaunchBest, enterAction(false, "maps", launchOnEnter = true, hasResults = true))
        assertEquals(EnterAction.LaunchBest, enterAction(false, "zzz", launchOnEnter = true, hasResults = false))
        assertEquals(EnterAction.Nothing, enterAction(false, "maps", launchOnEnter = false, hasResults = true))
    }

    @Test
    fun blankQueryNeverAsks() {
        for (q in listOf("", "   ", "\n\t")) {
            assertEquals(EnterAction.Nothing, enterAction(true, q, launchOnEnter = false, hasResults = false))
            assertEquals(EnterAction.LaunchBest, enterAction(true, q, launchOnEnter = true, hasResults = false))
        }
    }

    // The row ----------------------------------------------------------------------------

    @Test
    fun rowShowsLabelAndQuery() {
        rule.setContent { GlassTheme(reduceMotion = true) { AskClaudeRow("weather in cairo", onAsk = {}) } }
        rule.onNodeWithText("Ask Claude · Enter").assertExists()
        rule.onNodeWithText("weather in cairo").assertExists()
        rule.onNodeWithContentDescription("Ask Claude: weather in cairo").assertExists()
    }

    @Test
    fun rowLabelFollowsTheDefaultTarget() {
        val labels = mapOf(
            AskTarget.Agentdroid to "Ask Claude · Enter",
            AskTarget.ClaudeApp to "Ask Claude · Enter",
            AskTarget.ChatGpt to "Ask ChatGPT · Enter",
            AskTarget.MausBot to "Ask MausBot · Enter",
        )
        var target by mutableStateOf(AskTarget.Agentdroid)
        rule.setContent { GlassTheme(reduceMotion = true) { AskClaudeRow("hi", onAsk = {}, target = target) } }
        for ((t, label) in labels) {
            target = t
            rule.waitForIdle()
            rule.onNodeWithText(label).assertExists()
        }
        target = AskTarget.ChatGpt
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Ask ChatGPT: hi").assertExists()
    }

    @Test
    fun rowTapCallsAsk() {
        var asked = 0
        rule.setContent { GlassTheme(reduceMotion = true) { AskClaudeRow("weather in cairo", onAsk = { asked++ }) } }
        assertEquals("nothing is sent until the tap", 0, asked)
        rule.onNodeWithText("Ask Claude · Enter").performClick()
        assertEquals(1, asked)
    }

    @Test
    fun rowIs48dpPlus() {
        rule.setContent { GlassTheme(reduceMotion = true) { AskClaudeRow("x", onAsk = {}) } }
        rule.onNodeWithContentDescription("Ask Claude: x").assertHeightIsAtLeast(56.dp)
    }

    // Placement --------------------------------------------------------------------------

    private fun showList(reverse: Boolean, query: String = "cairo", ask: AskClaude? = AskClaude {}) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(reverseLayout = reverse) {
                        askClaudeItem(query, ask)
                        items((1..20).toList()) { Box(Modifier.height(80.dp)) { androidx.compose.foundation.text.BasicText("result $it") } }
                    }
                }
            }
        }
    }

    @Test
    fun rowSitsNextToTheBarWhenResultsGrowUp() {
        // reverse = true: the search bar is at the bottom and the list grows upward from it.
        showList(reverse = true)
        val row = rule.onNodeWithContentDescription("Ask Claude: cairo").getBoundsInRoot()
        val root = rule.onRoot().getBoundsInRoot()
        assertTrue("row bottom ${row.bottom} at root bottom ${root.bottom}", row.bottom >= root.bottom - 8.dp)
    }

    @Test
    fun rowSitsNextToTheBarWhenResultsGrowDown() {
        showList(reverse = false)
        val row = rule.onNodeWithContentDescription("Ask Claude: cairo").getBoundsInRoot()
        assertTrue("row top ${row.top}", row.top <= 8.dp)
    }

    @Test
    fun noRowWhenAiOffOrQueryBlank() {
        showList(reverse = false, ask = null)
        rule.onAllNodesWithText("Ask Claude · Enter").assertCountEquals(0)
    }

    @Test
    fun noRowForABlankQuery() {
        showList(reverse = false, query = "  ")
        rule.onAllNodesWithText("Ask Claude · Enter").assertCountEquals(0)
    }
}
