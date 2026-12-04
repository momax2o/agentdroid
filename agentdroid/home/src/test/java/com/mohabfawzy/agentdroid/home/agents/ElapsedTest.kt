package com.mohabfawzy.agentdroid.home.agents

import org.junit.Assert.assertEquals
import org.junit.Test

class ElapsedTest {
    private val minute = 60_000L
    private val now = 10_000_000_000L

    private fun ago(millis: Long) = Elapsed.short(now - millis, now)

    @Test
    fun minutes() {
        assertEquals("6m", ago(6 * minute))
        assertEquals("59m", ago(59 * minute + 59_000))
    }

    @Test
    fun underAMinuteIsOneLabel() {
        assertEquals("<1m", ago(0))
        assertEquals("<1m", ago(59_000))
    }

    @Test
    fun aClockAheadOfNowIsNotNegative() {
        assertEquals("<1m", Elapsed.short(now + 5 * minute, now))
    }

    @Test
    fun hoursWithMinutes() {
        assertEquals("1h 4m", ago(64 * minute))
        assertEquals("1h", ago(60 * minute))
        assertEquals("23h 59m", ago(24 * 60 * minute - minute))
    }

    @Test
    fun daysDropTheRest() {
        assertEquals("1d", ago(24 * 60 * minute))
        assertEquals("2d", ago(2 * 24 * 60 * minute + 5 * 60 * minute))
    }
}
