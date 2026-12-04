package com.mohabfawzy.agentdroid.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class BatteryInfo(val percent: Int, val charging: Boolean)

/** The battery from a `BATTERY_CHANGED` intent, or null when it carries no level. */
internal fun batteryInfoOf(intent: Intent?): BatteryInfo? {
    intent ?: return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return BatteryInfo(percent = (level * 100 / scale).coerceIn(0, 100), charging = charging)
}

/**
 * What Today needs from broadcasts (R16, R17): the time to the minute and the battery.
 * Nothing polls: [now] moves on `TIME_TICK`, `TIME_CHANGED` and `TIMEZONE_CHANGED`, and
 * [battery] on `BATTERY_CHANGED` (whose sticky value is read when the receiver is registered).
 *
 * The receivers exist only between [start] and [stop]; Today calls them from the
 * lifecycle (resumed and paused), so nothing is registered while Home is not on screen.
 * [refresh] counts the reasons to read the calendar again (a resume, the date or the
 * clock changing).
 */
internal class TodayBroadcasts(
    private val context: Context,
    private val clock: () -> LocalTime = { LocalTime.now() },
) {
    private val nowFlow = MutableStateFlow(minute(clock()))
    private val batteryFlow = MutableStateFlow<BatteryInfo?>(null)
    private val system24h = MutableStateFlow(DateFormat.is24HourFormat(context))
    private val refreshFlow = MutableStateFlow(0)

    val now: StateFlow<LocalTime> = nowFlow
    val battery: StateFlow<BatteryInfo?> = batteryFlow

    /** The system's 12/24 hour setting, read again on every [start]. */
    val is24hSystem: StateFlow<Boolean> = system24h

    /** Counts up on [start] and whenever the date, time or time zone changes. */
    val refresh: StateFlow<Int> = refreshFlow

    var isRegistered = false
        private set

    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            nowFlow.value = minute(clock())
            if (intent.action != Intent.ACTION_TIME_TICK) refreshFlow.value++
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            batteryFlow.value = batteryInfoOf(intent)
        }
    }

    /** Registers both receivers and reads the time, the battery and the 12/24 hour setting afresh. */
    fun start() {
        if (isRegistered) return
        isRegistered = true
        nowFlow.value = minute(clock())
        system24h.value = DateFormat.is24HourFormat(context)
        val time = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, timeReceiver, time, ContextCompat.RECEIVER_NOT_EXPORTED)
        val sticky = ContextCompat.registerReceiver(
            context,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        batteryFlow.value = batteryInfoOf(sticky)
        refreshFlow.value++
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        context.unregisterReceiver(timeReceiver)
        context.unregisterReceiver(batteryReceiver)
    }

    private fun minute(t: LocalTime): LocalTime = t.truncatedTo(ChronoUnit.MINUTES)
}
