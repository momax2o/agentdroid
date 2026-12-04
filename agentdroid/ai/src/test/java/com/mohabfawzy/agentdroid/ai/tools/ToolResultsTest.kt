package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolResultsTest {
    private val call = PlanStep.Call("toolu_call", "Sara", "+201001234567")
    private val alarm = PlanStep.Alarm("toolu_alarm", 7, 0, null)

    private fun content(r: JsonObject) = r["content"]!!.jsonPrimitive.content
    private fun isError(r: JsonObject) = r["is_error"]?.jsonPrimitive?.boolean ?: false

    @Test
    fun everyOutcomeHasContent() {
        StepOutcome.entries.forEach { outcome ->
            val r = toolResult(PlanRow(call, checked = true, outcome = outcome), PlanPhase.Ran)
            assertTrue(outcome.name, content(r).isNotBlank())
            assertEquals("tool_result", r["type"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun outcomeTexts() {
        fun text(o: StepOutcome) = content(toolResult(PlanRow(call, true, o), PlanPhase.Ran))
        assertEquals("Done.", text(StepOutcome.Done))
        assertEquals("Opened on the phone with everything filled in. The owner finishes it there.", text(StepOutcome.Opened))
        assertEquals("Ready on the phone, not opened yet.", text(StepOutcome.NotOpenedYet))
        assertEquals("The owner unticked this step. It did not run.", text(StepOutcome.Skipped))
        assertEquals("It failed to start on the phone.", text(StepOutcome.Failed))
    }

    @Test
    fun alarmAndTimerDoneIsSentToClockNeverDone() {
        val timer = PlanStep.Timer("toolu_timer", 600, null)
        listOf(alarm, timer).forEach { step ->
            val text = content(toolResult(PlanRow(step, true, StepOutcome.Done), PlanPhase.Ran))
            assertTrue(text, text.startsWith("Sent to the Clock app"))
            assertFalse(text, text.contains("Done"))
            assertFalse(isError(toolResult(PlanRow(step, true, StepOutcome.Done), PlanPhase.Ran)))
        }
    }

    @Test
    fun unresolvedAndFailedAreErrors() {
        val several = PlanStep.Unresolved("toolu_u", "call_contact", UnresolvedReason.SeveralContacts, "Sara", listOf("Sara Ahmed", "Sara Kamal"))
        val u = toolResult(PlanRow(several, checked = false), PlanPhase.Ran)
        assertTrue(isError(u))
        assertEquals("Not run: several contacts match Sara: Sara Ahmed, Sara Kamal.", content(u))
        assertTrue(isError(toolResult(PlanRow(call, true, StepOutcome.Failed), PlanPhase.Ran)))
        assertFalse(isError(toolResult(PlanRow(call, true, StepOutcome.Opened), PlanPhase.Ran)))
        assertNull(toolResult(PlanRow(call, true, StepOutcome.Opened), PlanPhase.Ran)["is_error"])
    }

    @Test
    fun everyUnresolvedReasonSaysNotRun() {
        UnresolvedReason.entries.forEach { reason ->
            val step = PlanStep.Unresolved("t", "send_message", reason, "Sara", listOf("a", "b"))
            val r = toolResult(PlanRow(step, false), PlanPhase.Proposed)
            assertTrue(reason.name, content(r).startsWith("Not run: "))
            assertTrue(reason.name, isError(r))
        }
    }

    @Test
    fun severalNumbersAndNoCountryCodeNameTheProblem() {
        val nums = PlanStep.Unresolved("t", "send_message", UnresolvedReason.SeveralNumbers, "Sara", listOf("+201001234567", "+201111111111"))
        assertEquals(
            "Not run: Sara has 2 phone numbers. Ask the owner which one.",
            content(toolResult(PlanRow(nums, false), PlanPhase.Ran)),
        )
        val cc = PlanStep.Unresolved("t", "send_message", UnresolvedReason.NoCountryCode, "Sara")
        assertEquals(
            "Not run: Sara's number needs a country code to use WhatsApp.",
            content(toolResult(PlanRow(cc, false), PlanPhase.Ran)),
        )
    }

    @Test
    fun noToolResultContainsAPhoneNumber() {
        val digits = Regex("\\d{7,}")
        val numbers = listOf("+201001234567", "+201111111111", "01001234567")
        UnresolvedReason.entries.forEach { reason ->
            val options = if (reason == UnresolvedReason.SeveralNumbers) numbers else listOf("Sara Ahmed", "Sara Kamal")
            val step = PlanStep.Unresolved("t", "send_message", reason, "Sara", options)
            assertFalse(reason.name, digits.containsMatchIn(content(toolResult(PlanRow(step, false), PlanPhase.Ran))))
        }
        val steps = listOf(
            PlanStep.Call("a", "Sara", "+201001234567"),
            PlanStep.Message("b", "Sara", "+201001234567", "201001234567", "hi", com.mohabfawzy.agentdroid.ai.model.MessageChannel.WhatsApp),
        )
        steps.forEach { step ->
            (StepOutcome.entries.map { it } + listOf(null)).forEach { o ->
                PlanPhase.entries.forEach { ph ->
                    val r = toolResult(PlanRow(step, true, o), ph)
                    assertFalse(digits.containsMatchIn(r.toString()))
                }
            }
        }
    }

    @Test
    fun phasesOverrideTheRow() {
        val cancelled = toolResult(PlanRow(call, true), PlanPhase.Cancelled)
        assertEquals("The owner cancelled the plan. Nothing ran.", content(cancelled))
        assertFalse(isError(cancelled))
        val notRun = toolResult(PlanRow(call, true), PlanPhase.NotRun)
        assertEquals("Not run: the owner didn't confirm it.", content(notRun))
    }

    @Test
    fun uncheckedRowWithNoOutcomeIsSkipped() {
        assertEquals(
            "The owner unticked this step. It did not run.",
            content(toolResult(PlanRow(call, checked = false), PlanPhase.Ran)),
        )
    }

    @Test
    fun resultCarriesToolUseId() {
        assertEquals("toolu_call", toolResult(PlanRow(call, true, StepOutcome.Done), PlanPhase.Ran)["tool_use_id"]!!.jsonPrimitive.content)
        assertEquals("toolu_alarm", toolResult(PlanRow(alarm, true), PlanPhase.Cancelled)["tool_use_id"]!!.jsonPrimitive.content)
    }
}
