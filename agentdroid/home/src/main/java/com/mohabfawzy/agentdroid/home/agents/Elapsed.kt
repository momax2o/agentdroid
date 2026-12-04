package com.mohabfawzy.agentdroid.home.agents

/** "6m", "1h 4m", "2d": how long ago something started, in the fewest words. */
object Elapsed {
    private const val MinuteMillis = 60_000L
    private const val HourMinutes = 60L
    private const val DayMinutes = 24 * HourMinutes

    /**
     * The time from [sinceMillis] to [nowMillis]. Under a minute is "<1m" (and so is a [sinceMillis] in
     * the future: clocks drift). Hours keep their minutes ("1h 4m", "2h"); days drop everything else.
     */
    fun short(sinceMillis: Long, nowMillis: Long): String {
        val minutes = (nowMillis - sinceMillis).coerceAtLeast(0L) / MinuteMillis
        return when {
            minutes < 1 -> "<1m"
            minutes < HourMinutes -> "${minutes}m"
            minutes < DayMinutes -> {
                val hours = minutes / HourMinutes
                val rest = minutes % HourMinutes
                if (rest == 0L) "${hours}h" else "${hours}h ${rest}m"
            }
            else -> "${minutes / DayMinutes}d"
        }
    }
}
