package com.mohabfawzy.agentdroid.home.today

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTextTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test
    fun compactRange12h() {
        assertEquals("12–2", TimeText.compactRange(t(12), t(14), is24h = false))
        assertEquals("9:30–11", TimeText.compactRange(t(9, 30), t(11), is24h = false))
        assertEquals("11–1", TimeText.compactRange(t(11), t(13), is24h = false))
    }

    @Test
    fun compactRange24h() {
        assertEquals("12:00–14:00", TimeText.compactRange(t(12), t(14), is24h = true))
        assertEquals("09:30–11:00", TimeText.compactRange(t(9, 30), t(11), is24h = true))
    }

    @Test
    fun timeKeepsMinutes() {
        assertEquals("11:00", TimeText.time(t(11), is24h = true))
        assertEquals("11:00", TimeText.time(t(11), is24h = false))
        assertEquals("2:05", TimeText.time(t(14, 5), is24h = false))
        assertEquals("14:05", TimeText.time(t(14, 5), is24h = true))
        assertEquals("12:00", TimeText.time(t(0), is24h = false))
    }

    @Test
    fun durationFormat() {
        assertEquals("1h 19m", TimeText.duration(79))
        assertEquals("45m", TimeText.duration(45))
        assertEquals("2h", TimeText.duration(120))
        assertEquals("0m", TimeText.duration(0))
    }
}
