package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.model.CallIntent
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlanCardTest {
    @get:Rule
    val rule = createComposeRule()

    private val maps = PlanStep.OpenApp("t1", "Maps", "com.maps")
    private val alarm = PlanStep.Alarm("t2", 7, 30, "Gym")

    @Test
    fun doCountFollowsTicks() {
        rule.setContent {
            var rows by mutableStateOf(listOf(PlanRow(maps, true), PlanRow(alarm, true)))
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(rows, PlanPhase.Proposed, true, { id, on -> rows = rows.map { if (it.step.toolUseId == id) it.copy(checked = on) else it } }, {}, {}, {})
            }
        }
        rule.onNodeWithText("Do 2 things").assertIsDisplayed()
        rule.onNodeWithTag("plan-check-t2").performClick()
        rule.onNodeWithText("Do 1 thing").assertIsDisplayed()
    }

    @Test
    fun doDisabledAtZero() {
        var confirmed = false
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(listOf(PlanRow(maps, false)), PlanPhase.Proposed, true, { _, _ -> }, { confirmed = true }, {}, {})
            }
        }
        rule.onNodeWithText("Do 0 things").assertIsNotEnabled()
        rule.onNodeWithText("Do 0 things").performClick()
        assertTrue(!confirmed)
    }

    @Test
    fun unresolvedRowCheckboxDisabledAndExplains() {
        val step = PlanStep.Unresolved("u1", "send_message", UnresolvedReason.NoContact, "Sam")
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(listOf(PlanRow(step, false), PlanRow(maps, true)), PlanPhase.Proposed, true, { _, _ -> }, {}, {}, {})
            }
        }
        rule.onNodeWithTag("plan-check-u1").assertIsNotEnabled()
        rule.onNodeWithText("No contact called “Sam”.").assertIsDisplayed()
        rule.onNodeWithText("Do 1 thing").assertIsDisplayed()
    }

    @Test
    fun whatsAppRowShowsFullTextAndNote() {
        val text = "Running late, start without me and I will join around half past six, sorry about this!"
        val step = PlanStep.Message("m1", "Sam", "+201001112222", "201001112222", text, MessageChannel.WhatsApp)
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(listOf(PlanRow(step, true)), PlanPhase.Proposed, true, { _, _ -> }, {}, {}, {})
            }
        }
        rule.onNodeWithText("WhatsApp Sam").assertIsDisplayed()
        rule.onNodeWithText(text).assertIsDisplayed()
        rule.onNodeWithText("Opens WhatsApp for you to finish.").assertIsDisplayed()
    }

    @Test
    fun cancelAndDoAreSeparated() {
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(listOf(PlanRow(maps, true)), PlanPhase.Proposed, true, { _, _ -> }, {}, {}, {})
            }
        }
        rule.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Do 1 thing").assertHeightIsAtLeast(48.dp)
        val cancel = rule.onNodeWithText("Cancel").getBoundsInRoot()
        val doIt = rule.onNodeWithText("Do 1 thing").getBoundsInRoot()
        assertTrue("gap ${doIt.left - cancel.right}", doIt.left - cancel.right >= 16.dp)
    }

    @Test
    fun ranShowsOutcomesAndOpenButton() {
        val msg = PlanStep.Message("m1", "Sam", "+2010", null, "hi", MessageChannel.Sms)
        val call = PlanStep.Call("c1", "Mum", "+2011", CallIntent.Dial)
        val rows = listOf(
            PlanRow(alarm, true, StepOutcome.Done),
            PlanRow(msg, true, StepOutcome.Opened),
            PlanRow(call, true, StepOutcome.NotOpenedYet),
            PlanRow(maps, false, StepOutcome.Skipped),
        )
        var opened: String? = null
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(rows, PlanPhase.Ran, true, { _, _ -> }, {}, {}, { opened = it })
            }
        }
        rule.onNodeWithText("Sent to Clock").assertIsDisplayed()
        rule.onNodeWithText("Opened").assertIsDisplayed()
        rule.onNodeWithText("Skipped").assertIsDisplayed()
        rule.onNodeWithText("Open").performClick()
        assertEquals("c1", opened)
        rule.onNodeWithText("Done").assertDoesNotExistCompat()
    }

    @Test
    fun cancelledAndNotRunShowOneLine() {
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) {
                PlanCard(listOf(PlanRow(maps, true)), PlanPhase.Cancelled, true, { _, _ -> }, {}, {}, {})
            }
        }
        rule.onNodeWithText("Cancelled").assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistCompat() =
    this.assertDoesNotExist()
