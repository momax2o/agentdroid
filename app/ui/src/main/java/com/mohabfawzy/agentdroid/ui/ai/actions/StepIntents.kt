package com.mohabfawzy.agentdroid.ui.ai.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import java.net.URLEncoder

/**
 * The Android intent for each plan step. Nothing here places a call or sends a message: the dialer and
 * the messaging apps open prefilled and the owner presses the button.
 */
object StepIntents {
    fun alarm(step: PlanStep.Alarm): Intent = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, step.hour)
        .putExtra(AlarmClock.EXTRA_MINUTES, step.minute)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        .also { i -> step.label?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) } }

    fun timer(step: PlanStep.Timer): Intent = Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, step.seconds)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        .also { i -> step.label?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it) } }

    fun event(step: PlanStep.Event): Intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, step.startMillis)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, step.endMillis)
        .putExtra(CalendarContract.Events.TITLE, step.title)
        .also { i -> step.location?.let { i.putExtra(CalendarContract.Events.EVENT_LOCATION, it) } }

    /** Always the dialer, prefilled with the full number. */
    fun call(step: PlanStep.Call): Intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialable(step.number), null))

    /**
     * Throws [IllegalArgumentException] for a WhatsApp step with no digits or no WhatsApp package, so a
     * message never falls back to another app or channel.
     */
    fun message(step: PlanStep.Message, whatsAppPackage: String?): Intent = when (step.channel) {
        MessageChannel.Sms ->
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", dialable(step.number), null))
                .putExtra("sms_body", step.text)

        MessageChannel.WhatsApp -> {
            val digits = requireNotNull(step.waDigits) { "WhatsApp step without digits" }
            val pkg = requireNotNull(whatsAppPackage) { "WhatsApp is not installed" }
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=${encode(step.text)}")).setPackage(pkg)
        }
    }

    fun openApp(context: Context, step: PlanStep.OpenApp): Intent? =
        context.packageManager.getLaunchIntentForPackage(step.packageName)

    /** A trunk "(0)" written right after the country code is dropped, as [com.mohabfawzy.agentdroid.ai.model.waDigitsOf] does. */
    private val trunkZero = Regex("""^(\s*(?:\+|00)\s*\d{1,3})\s*\(0\)""")

    private fun dialable(number: String) = trunkZero.replaceFirst(number, "$1")
        .filter { it.isDigit() || it == '+' || it == '*' || it == '#' }

    /** Percent-encodes everything but unreserved characters, with a space as %20 (never "+"). */
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")
        .replace("+", "%20").replace("*", "%2A").replace("%7E", "~")
}
