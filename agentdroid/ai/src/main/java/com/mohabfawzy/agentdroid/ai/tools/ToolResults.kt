package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import com.mohabfawzy.agentdroid.ai.model.isSilent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The `tool_result` block that answers one `tool_use` of a plan. A phase that stopped the plan wins over
 * the row. Unresolved and failed steps are errors. Alarm and timer are only "sent to the Clock app":
 * the intent was started, and the clock app may still refuse it.
 */
fun toolResult(row: PlanRow, phase: PlanPhase): JsonObject {
    val step = row.step
    val (text, isError) = when {
        phase == PlanPhase.Cancelled -> "The owner cancelled the plan. Nothing ran." to false
        phase == PlanPhase.NotRun -> NOT_CONFIRMED to false
        step is PlanStep.Unresolved -> unresolvedText(step) to true
        row.outcome == StepOutcome.Done ->
            (if (step.isSilent) "Sent to the Clock app. It may still need the owner to confirm there." else "Done.") to false
        row.outcome == StepOutcome.Opened ->
            "Opened on the phone with everything filled in. The owner finishes it there." to false
        row.outcome == StepOutcome.NotOpenedYet -> "Ready on the phone, not opened yet." to false
        row.outcome == StepOutcome.Skipped -> SKIPPED to false
        row.outcome == StepOutcome.Failed -> "It failed to start on the phone." to true
        !row.checked -> SKIPPED to false
        else -> NOT_CONFIRMED to false
    }
    return buildJsonObject {
        put("type", "tool_result")
        put("tool_use_id", step.toolUseId)
        put("content", text)
        if (isError) put("is_error", true)
    }
}

private const val SKIPPED = "The owner unticked this step. It did not run."
private const val NOT_CONFIRMED = "Not run: the owner didn't confirm it."

private fun unresolvedText(step: PlanStep.Unresolved): String {
    val who = step.subject
    val list = step.options.joinToString(", ")
    val why = when (step.reason) {
        UnresolvedReason.InvalidInput -> "the request for $who was incomplete or invalid."
        UnresolvedReason.NoContact -> "no contact called $who."
        UnresolvedReason.SeveralContacts -> "several contacts match $who: $list."
        // Never the numbers themselves: they stay on the owner's screen, not in the request to Claude.
        UnresolvedReason.SeveralNumbers -> "$who has ${step.options.size} phone numbers. Ask the owner which one."
        UnresolvedReason.NoNumber -> "$who has no phone number."
        UnresolvedReason.NoCountryCode -> "$who's number needs a country code to use WhatsApp."
        UnresolvedReason.NoWhatsApp -> "WhatsApp isn't installed."
        UnresolvedReason.NoApp -> "no app called $who."
        UnresolvedReason.SeveralApps -> "several apps match $who: $list."
        UnresolvedReason.ContactsOff -> "contacts access is off, so $who can't be looked up."
    }
    return "Not run: $why"
}
