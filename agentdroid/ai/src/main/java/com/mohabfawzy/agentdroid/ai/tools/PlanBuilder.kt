package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.AppMatch
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactNumber
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.ToolUse
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import java.time.ZoneId

/**
 * Turns Claude's tool calls into plan rows, one per call and in order. Every field of a row comes from
 * the validated arguments or from the phone's own lookup, never from text Claude wrote about the step.
 * A row that could reach the wrong person or nothing at all becomes an unchecked [PlanStep.Unresolved].
 */
class PlanBuilder(
    private val contacts: ContactResolver,
    private val apps: AppResolver,
    private val whatsAppPackage: () -> String?,
    private val zone: () -> ZoneId,
) {
    suspend fun build(uses: List<ToolUse>): List<PlanRow> = uses.map { use ->
        val step = stepFor(use)
        PlanRow(step, checked = step !is PlanStep.Unresolved)
    }

    private suspend fun stepFor(use: ToolUse): PlanStep = when (val parsed = ToolInputs.parse(use)) {
        is ParsedTool.Invalid -> unresolved(use, UnresolvedReason.InvalidInput, parsed.toolName)

        is ParsedTool.OpenApp -> when (val m = apps.resolve(parsed.appName)) {
            is AppMatch.One -> PlanStep.OpenApp(use.id, m.label, m.packageName)
            is AppMatch.Several -> unresolved(use, UnresolvedReason.SeveralApps, parsed.appName, m.labels)
            AppMatch.None -> unresolved(use, UnresolvedReason.NoApp, parsed.appName)
        }

        is ParsedTool.Call -> when (val t = target(use, parsed.contactName)) {
            is Target.Failed -> t.step
            is Target.Chosen -> PlanStep.Call(use.id, t.displayName, t.number.number)
        }

        is ParsedTool.Message -> when (val t = target(use, parsed.contactName)) {
            is Target.Failed -> t.step
            is Target.Chosen -> when (parsed.channel) {
                MessageChannel.Sms ->
                    PlanStep.Message(use.id, t.displayName, t.number.number, null, parsed.text, MessageChannel.Sms)

                MessageChannel.WhatsApp -> when {
                    whatsAppPackage() == null -> unresolved(use, UnresolvedReason.NoWhatsApp, t.displayName)
                    else -> {
                        val digits = whatsAppDigits(t.number)
                            ?: return unresolved(use, UnresolvedReason.NoCountryCode, t.displayName)
                        PlanStep.Message(use.id, t.displayName, t.number.number, digits, parsed.text, MessageChannel.WhatsApp)
                    }
                }
            }
        }

        is ParsedTool.Alarm -> PlanStep.Alarm(use.id, parsed.hour, parsed.minute, parsed.label)
        is ParsedTool.Timer -> PlanStep.Timer(use.id, parsed.seconds, parsed.label)

        is ParsedTool.Event -> {
            val z = zone()
            val start = parsed.start.atZone(z).toInstant().toEpochMilli()
            val end = parsed.end?.atZone(z)?.toInstant()?.toEpochMilli() ?: (start + ONE_HOUR_MILLIS)
            PlanStep.Event(use.id, parsed.title, start, end, parsed.location)
        }
    }

    private sealed interface Target {
        class Chosen(val displayName: String, val number: ContactNumber) : Target
        class Failed(val step: PlanStep.Unresolved) : Target
    }

    /** Looks the contact up and picks the one number to use, or says why it can't be picked. */
    private suspend fun target(use: ToolUse, askedFor: String): Target = when (val m = contacts.resolve(askedFor)) {
        ContactMatch.None -> Target.Failed(unresolved(use, UnresolvedReason.NoContact, askedFor))
        ContactMatch.PermissionMissing -> Target.Failed(unresolved(use, UnresolvedReason.ContactsOff, askedFor))
        is ContactMatch.Several -> Target.Failed(unresolved(use, UnresolvedReason.SeveralContacts, askedFor, m.names))
        is ContactMatch.One -> pickNumber(use, m)
    }

    /**
     * One distinct number: use it. Several: use the contact's super-primary if exactly one is marked,
     * otherwise ask. The owner is never given a silent pick between numbers.
     */
    private fun pickNumber(use: ToolUse, m: ContactMatch.One): Target {
        val distinct = m.numbers.groupBy { normalise(it.number) }.values
            .map { same -> same.first().copy(isSuperPrimary = same.any { it.isSuperPrimary }) }
        val chosen = when {
            distinct.isEmpty() -> return Target.Failed(unresolved(use, UnresolvedReason.NoNumber, m.displayName))
            distinct.size == 1 -> distinct.single()
            else -> distinct.singleOrNull { it.isSuperPrimary }
        } ?: return Target.Failed(
            unresolved(use, UnresolvedReason.SeveralNumbers, m.displayName, distinct.map { it.number }),
        )
        return Target.Chosen(m.displayName, chosen)
    }

    /**
     * The WhatsApp digits are derived from the written number, which must start with "+" or "00": a
     * country code is never guessed. A resolver's [ContactNumber.waDigits] is only a cross-check; if it
     * is missing or names different digits, the row is refused so the row and the intent cannot differ.
     */
    private fun whatsAppDigits(n: ContactNumber): String? {
        val written = normalise(n.number)
        val digits = when {
            written.startsWith("+") -> written.removePrefix("+")
            written.startsWith("00") -> written.removePrefix("00")
            else -> return null
        }
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        return digits.takeIf { it == n.waDigits }
    }

    private fun normalise(number: String) = number.filter { it.isDigit() || it == '+' }

    private fun unresolved(
        use: ToolUse,
        reason: UnresolvedReason,
        subject: String,
        options: List<String> = emptyList(),
    ) = PlanStep.Unresolved(use.id, use.name, reason, subject, options)

    private companion object {
        const val ONE_HOUR_MILLIS = 3_600_000L
    }
}
