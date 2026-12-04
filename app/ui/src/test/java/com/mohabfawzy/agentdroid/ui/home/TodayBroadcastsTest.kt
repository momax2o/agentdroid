package com.mohabfawzy.agentdroid.ui.home

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** R16 and R17: the receivers exist only between start and stop, and nothing polls. */
@RunWith(RobolectricTestRunner::class)
class TodayBroadcastsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private var clockNow = LocalTime.of(9, 41, 30)
    private val broadcasts = TodayBroadcasts(app) { clockNow }

    private fun registered() = shadowOf(app).registeredReceivers.size

    @Test
    fun nothingIsRegisteredUntilStarted() {
        val base = registered()
        assertFalse(broadcasts.isRegistered)
        broadcasts.start()
        assertTrue(broadcasts.isRegistered)
        val during = registered()
        assertTrue("start registers receivers", during > base)
        broadcasts.start()
        assertEquals("start twice registers once", during, registered())
        broadcasts.stop()
        assertEquals(base, registered())
        broadcasts.stop()
        assertEquals(base, registered())
    }

    @Test
    fun theTimeIsTruncatedToTheMinuteAndMovesOnTicks() {
        assertEquals(LocalTime.of(9, 41), broadcasts.now.value)
        broadcasts.start()
        clockNow = LocalTime.of(9, 42, 0)
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(LocalTime.of(9, 42), broadcasts.now.value)
        broadcasts.stop()
    }

    @Test
    fun aDateOrTimeChangeAsksForTheCalendarAgainButATickDoesNot() {
        broadcasts.start()
        val afterStart = broadcasts.refresh.value
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(afterStart, broadcasts.refresh.value)
        app.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(afterStart + 1, broadcasts.refresh.value)
        app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(afterStart + 2, broadcasts.refresh.value)
        broadcasts.stop()
    }

    @Test
    fun batteryComesFromTheBroadcast() {
        broadcasts.start()
        app.sendBroadcast(batteryIntent(level = 15, scale = 100, status = BatteryManager.BATTERY_STATUS_DISCHARGING))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(BatteryInfo(15, charging = false), broadcasts.battery.value)
        app.sendBroadcast(batteryIntent(level = 64, scale = 100, status = BatteryManager.BATTERY_STATUS_CHARGING))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(BatteryInfo(64, charging = true), broadcasts.battery.value)
        broadcasts.stop()
    }

    @Test
    fun batteryIntentParsing() {
        assertNull(batteryInfoOf(null))
        assertNull(batteryInfoOf(Intent(Intent.ACTION_BATTERY_CHANGED)))
        assertEquals(BatteryInfo(50, true), batteryInfoOf(batteryIntent(25, 50, BatteryManager.BATTERY_STATUS_FULL)))
    }

    private fun batteryIntent(level: Int, scale: Int, status: Int) = Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_LEVEL, level)
        .putExtra(BatteryManager.EXTRA_SCALE, scale)
        .putExtra(BatteryManager.EXTRA_STATUS, status)
}
