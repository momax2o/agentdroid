package com.mohabfawzy.agentdroid.ui.ai.actions

import android.app.Application
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StepIntentsTest {
    @Test
    fun alarmSkipsUi() {
        val i = StepIntents.alarm(PlanStep.Alarm("t", 7, 30, "Gym"))
        assertEquals(AlarmClock.ACTION_SET_ALARM, i.action)
        assertEquals(7, i.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, i.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertEquals("Gym", i.getStringExtra(AlarmClock.EXTRA_MESSAGE))
        assertTrue(i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
        assertFalse(StepIntents.alarm(PlanStep.Alarm("t", 7, 30, null)).hasExtra(AlarmClock.EXTRA_MESSAGE))
    }

    @Test
    fun timerSkipsUi() {
        val i = StepIntents.timer(PlanStep.Timer("t", 600, "Tea"))
        assertEquals(AlarmClock.ACTION_SET_TIMER, i.action)
        assertEquals(600, i.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
        assertEquals("Tea", i.getStringExtra(AlarmClock.EXTRA_MESSAGE))
        assertTrue(i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
    }

    @Test
    fun eventCarriesTimesAndTitle() {
        val i = StepIntents.event(PlanStep.Event("t", "Dentist", 1_000L, 2_000L, "Clinic"))
        assertEquals(Intent.ACTION_INSERT, i.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, i.data)
        assertEquals(1_000L, i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1))
        assertEquals(2_000L, i.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1))
        assertEquals("Dentist", i.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals("Clinic", i.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
    }

    @Test
    fun callAlwaysOpensDialer() {
        val i = StepIntents.call(PlanStep.Call("t", "Sara", "+20 100 123 4567"))
        assertEquals(Intent.ACTION_DIAL, i.action)
        assertEquals("tel", i.data?.scheme)
        assertEquals("+201001234567", i.data?.schemeSpecificPart)
    }

    @Test
    fun smsPrefillsBody() {
        val i = StepIntents.message(
            PlanStep.Message("t", "Sara", "+201001234567", null, "On my way", MessageChannel.Sms),
            whatsAppPackage = "com.whatsapp",
        )
        assertEquals(Intent.ACTION_SENDTO, i.action)
        assertEquals("smsto", i.data?.scheme)
        assertEquals("+201001234567", i.data?.schemeSpecificPart)
        assertEquals("On my way", i.getStringExtra("sms_body"))
        assertNull(i.`package`)
    }

    @Test
    fun whatsAppUrlAndPackage() {
        val i = StepIntents.message(
            PlanStep.Message("t", "Sara", "+201001234567", "201001234567", "I'm late", MessageChannel.WhatsApp),
            whatsAppPackage = "com.whatsapp",
        )
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals("https://wa.me/201001234567?text=I%27m%20late", i.data.toString())
        assertEquals("com.whatsapp", i.`package`)
    }

    @Test
    fun whatsAppNeedsDigitsAndPackage() {
        val step = PlanStep.Message("t", "Sara", "+201001234567", "201001234567", "Hi", MessageChannel.WhatsApp)
        assertTrue(runCatching { StepIntents.message(step, null) }.isFailure)
        assertTrue(runCatching { StepIntents.message(step.copy(waDigits = null), "com.whatsapp") }.isFailure)
    }

    @Test
    fun openAppNullWhenMissing() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertNull(StepIntents.openApp(context, PlanStep.OpenApp("t", "Nope", "com.example.missing")))
    }

    @Test
    fun trunkZeroIsDroppedForCallAndSms() {
        val call = StepIntents.call(PlanStep.Call("t", "Sara", "+44 (0)20 7946 0018"))
        assertEquals("+442079460018", call.data!!.schemeSpecificPart)
        val sms = StepIntents.message(PlanStep.Message("t", "Sara", "+44 (0)20 7946 0018", null, "hi", MessageChannel.Sms), null)
        assertEquals("+442079460018", sms.data!!.schemeSpecificPart)
        // A local number keeps its own leading zero.
        assertEquals("00442079460018", StepIntents.call(PlanStep.Call("t", "Sara", "0044 (0)20 7946 0018")).data!!.schemeSpecificPart)
        assertEquals("01001234567", StepIntents.call(PlanStep.Call("t", "Sara", "010 0123 4567")).data!!.schemeSpecificPart)
    }
}
