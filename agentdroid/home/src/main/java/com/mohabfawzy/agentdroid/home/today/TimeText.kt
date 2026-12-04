package com.mohabfawzy.agentdroid.home.today

import java.time.LocalTime

/** The times and spans Today prints. Pure, so the sentences can be tested without a device. */
object TimeText {
    private const val Dash = '–'

    /** "11:00" in both forms: 24 h pads the hour ("09:41"), 12 h keeps the minutes and drops am/pm ("9:41"). */
    fun time(t: LocalTime, is24h: Boolean): String =
        if (is24h) "%02d:%02d".format(t.hour, t.minute) else "%d:%02d".format(hour12(t), t.minute)

    /** 12 h: "12–2", "9:30–11" (minutes only when not zero); 24 h: "12:00–14:00". */
    fun compactRange(a: LocalTime, b: LocalTime, is24h: Boolean): String =
        if (is24h) "${time(a, true)}$Dash${time(b, true)}" else "${compact12(a)}$Dash${compact12(b)}"

    /** "1h 19m", "2h", "45m". */
    fun duration(minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        val h = m / 60
        val rest = m % 60
        return when {
            h == 0 -> "${rest}m"
            rest == 0 -> "${h}h"
            else -> "${h}h ${rest}m"
        }
    }

    /** The label under the timeline for [hour] (0-23): 24 h as is, 12 h on the clock face. */
    fun hourLabel(hour: Int, is24h: Boolean): String =
        if (is24h) hour.toString() else (if (hour % 12 == 0) 12 else hour % 12).toString()

    private fun hour12(t: LocalTime): Int = if (t.hour % 12 == 0) 12 else t.hour % 12

    private fun compact12(t: LocalTime): String =
        if (t.minute == 0) hour12(t).toString() else "%d:%02d".format(hour12(t), t.minute)
}
