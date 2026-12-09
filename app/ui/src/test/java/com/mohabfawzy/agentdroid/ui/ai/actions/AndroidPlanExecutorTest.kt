package com.mohabfawzy.agentdroid.ui.ai.actions

import android.app.Application
import android.content.Intent
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AndroidPlanExecutorTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val executor = AndroidPlanExecutor(app, Dispatchers.Unconfined)

    @Test
    fun alarmIsSentToClockInANewTask() {
        val outcome = runBlocking { executor.runSilent(PlanStep.Alarm("t", 7, 0, null)) }
        assertEquals(StepOutcome.Done, outcome)
        val started = shadowOf(app).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, started.action)
        assertNotEquals(0, started.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun callOpensTheDialer() {
        val outcome = runBlocking { executor.open(PlanStep.Call("t", "Sara", "+201001234567")) }
        assertEquals(StepOutcome.Opened, outcome)
        assertEquals(Intent.ACTION_DIAL, shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun whatsAppWithoutTheAppFails() {
        assertNull(executor.whatsAppPackage())
        val step = PlanStep.Message("t", "Sara", "+201001234567", "201001234567", "Hi", MessageChannel.WhatsApp)
        assertEquals(StepOutcome.Failed, runBlocking { executor.open(step) })
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun missingAppAndUnresolvedStepsFail() {
        assertEquals(StepOutcome.Failed, runBlocking { executor.open(PlanStep.OpenApp("t", "X", "com.example.missing")) })
        val unresolved = PlanStep.Unresolved("t", "call_contact", UnresolvedReason.NoContact, "Sara")
        assertEquals(StepOutcome.Failed, runBlocking { executor.open(unresolved) })
        assertEquals(StepOutcome.Failed, runBlocking { executor.runSilent(PlanStep.Call("t", "Sara", "1")) })
    }

    @Test
    fun whatsAppPackageIsFoundWhenInstalled() {
        shadowOf(app.packageManager).installPackage(
            android.content.pm.PackageInfo().apply {
                packageName = "com.whatsapp.w4b"
                applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.whatsapp.w4b" }
            },
        )
        assertEquals("com.whatsapp.w4b", executor.whatsAppPackage())
    }
}
