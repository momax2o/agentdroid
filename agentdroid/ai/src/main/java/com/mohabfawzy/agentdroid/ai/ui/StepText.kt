package com.mohabfawzy.agentdroid.ai.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** The row's headline. An unresolved step's headline is the reason it cannot run. */
@Composable
fun stepTitle(step: PlanStep): String = when (step) {
    is PlanStep.OpenApp -> stringResource(R.string.ai_step_open_app, step.label)
    is PlanStep.Call -> stringResource(R.string.ai_step_call, step.contactName)
    is PlanStep.Message -> when (step.channel) {
        MessageChannel.Sms -> stringResource(R.string.ai_step_sms, step.contactName)
        MessageChannel.WhatsApp -> stringResource(R.string.ai_step_whatsapp, step.contactName)
    }
    is PlanStep.Alarm -> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, step.hour)
            set(Calendar.MINUTE, step.minute)
        }
        val time = android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(cal.time)
        stringResource(R.string.ai_step_alarm, time)
    }
    is PlanStep.Timer -> stringResource(R.string.ai_step_timer, DateUtils.formatElapsedTime(step.seconds.toLong()))
    is PlanStep.Event -> stringResource(R.string.ai_step_event, step.title)
    is PlanStep.Unresolved -> unresolvedText(step)
}

/** The full message text, the event's time range (and place), or the alarm or timer label. */
@Composable
fun stepDetail(step: PlanStep): String? = when (step) {
    is PlanStep.Message -> step.text
    is PlanStep.Call -> step.number
    is PlanStep.Alarm -> step.label?.takeIf { it.isNotBlank() }
    is PlanStep.Timer -> step.label?.takeIf { it.isNotBlank() }
    is PlanStep.Event -> {
        val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val range = stringResource(R.string.ai_step_event_time, fmt.format(Date(step.startMillis)), fmt.format(Date(step.endMillis)))
        if (step.location.isNullOrBlank()) range else range + "\n" + step.location
    }
    else -> null
}

/** What will happen when the row runs, in meta style. Null when there is nothing to add. */
@Composable
fun stepNote(step: PlanStep, canCall: Boolean): String? = when (step) {
    is PlanStep.Message -> stringResource(
        if (step.channel == MessageChannel.WhatsApp) R.string.ai_note_whatsapp else R.string.ai_note_sms,
    )
    is PlanStep.Call -> stringResource(if (canCall) R.string.ai_note_call else R.string.ai_note_dial)
    is PlanStep.Event -> stringResource(R.string.ai_note_event)
    is PlanStep.Alarm, is PlanStep.Timer -> stringResource(R.string.ai_note_silent)
    else -> null
}

@Composable
private fun unresolvedText(step: PlanStep.Unresolved): String {
    val options = step.options.joinToString(", ")
    return when (step.reason) {
        UnresolvedReason.InvalidInput -> stringResource(R.string.ai_unresolved_invalid)
        UnresolvedReason.NoContact -> stringResource(R.string.ai_unresolved_no_contact, step.subject)
        UnresolvedReason.SeveralContacts -> stringResource(R.string.ai_unresolved_several, step.subject, options)
        UnresolvedReason.SeveralNumbers -> stringResource(R.string.ai_unresolved_several_numbers, step.subject, options)
        UnresolvedReason.NoNumber -> stringResource(R.string.ai_unresolved_no_number, step.subject)
        UnresolvedReason.NoCountryCode -> stringResource(R.string.ai_unresolved_no_country, step.subject)
        UnresolvedReason.NoWhatsApp -> stringResource(R.string.ai_unresolved_no_whatsapp)
        UnresolvedReason.NoApp -> stringResource(R.string.ai_unresolved_no_app, step.subject)
        UnresolvedReason.SeveralApps -> stringResource(R.string.ai_unresolved_several_apps, step.subject, options)
        UnresolvedReason.ContactsOff -> stringResource(R.string.ai_unresolved_contacts_off)
    }
}
