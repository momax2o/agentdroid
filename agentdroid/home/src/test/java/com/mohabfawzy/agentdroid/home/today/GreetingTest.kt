package com.mohabfawzy.agentdroid.home.today

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun ev(title: String, from: LocalTime, to: LocalTime) = TimedEvent(title, from, to)

    @Test
    fun salutationBoundaries() {
        fun at(h: Int, m: Int) = Greeting.build(t(h, m), 0, emptyList()).salutation
        assertEquals(Salutation.Night, at(4, 59))
        assertEquals(Salutation.Morning, at(5, 0))
        assertEquals(Salutation.Morning, at(11, 59))
        assertEquals(Salutation.Afternoon, at(12, 0))
        assertEquals(Salutation.Afternoon, at(16, 59))
        assertEquals(Salutation.Evening, at(17, 0))
        assertEquals(Salutation.Evening, at(21, 59))
        assertEquals(Salutation.Night, at(22, 0))
        assertEquals(Salutation.Night, at(0, 0))
    }

    /** 09:41 with 4 waiting and a gap between two events that starts within 3 h. */
    @Test
    fun waitingThenFree() {
        val model = Greeting.build(
            now = t(9, 41),
            waitingCount = 4,
            events = listOf(ev("Standup", t(8, 30), t(9, 30)), ev("Review", t(14), t(15))),
        )
        assertEquals(
            listOf(DayClause.Waiting(4), DayClause.Free(t(9, 41), t(14))),
            model.clauses,
        )
    }

    /** The first gap starts when the current meeting ends, but "Now" comes first (rule 1). */
    @Test
    fun meetingEndingIntoAGapStillSaysNow() {
        val model = Greeting.build(
            now = t(9, 41),
            waitingCount = 4,
            events = listOf(ev("Standup", t(9), t(10)), ev("Review", t(14), t(15))),
        )
        assertEquals(listOf(DayClause.Waiting(4), DayClause.Now("Standup", t(10))), model.clauses)
    }

    @Test
    fun freeNeedsSixtyMinutes() {
        // 45 minutes between the two meetings, and 10 minutes before the first one.
        val model = Greeting.build(
            now = t(9, 50),
            waitingCount = 0,
            events = listOf(ev("A", t(10), t(11)), ev("B", t(11, 45), t(13))),
        )
        assertEquals(listOf<DayClause>(DayClause.Next("A", t(10))), model.clauses)
    }

    @Test
    fun freeMustStartWithinThreeHours() {
        val model = Greeting.build(
            now = t(8, 0),
            waitingCount = 0,
            events = listOf(ev("Late", t(12), t(13))),
        )
        // The only gap runs 08:00 to 12:00 and starts now: that is within 3 h.
        assertEquals(listOf<DayClause>(DayClause.Free(t(8), t(12))), model.clauses)

        val far = Greeting.build(
            now = t(8, 0),
            waitingCount = 0,
            events = listOf(ev("Early", t(8), t(8, 30)), ev("Evening", t(18), t(19))),
        )
        // The meeting at 08:00 spans now, so it is "Now"; the gap would start at 08:30.
        assertEquals(listOf<DayClause>(DayClause.Now("Early", t(8, 30))), far.clauses)

        val beyond = Greeting.build(
            now = t(8, 0),
            waitingCount = 0,
            events = listOf(ev("A", t(8, 5), t(12)), ev("B", t(15), t(16))),
        )
        // The gap 12:00-15:00 starts 4 h from now.
        assertEquals(listOf<DayClause>(DayClause.Next("A", t(8, 5))), beyond.clauses)
    }

    @Test
    fun inMeetingSaysNow() {
        val model = Greeting.build(
            now = t(10, 30),
            waitingCount = 0,
            events = listOf(ev("Design review", t(10), t(11, 15))),
        )
        assertEquals(listOf<DayClause>(DayClause.Now("Design review", t(11, 15))), model.clauses)
    }

    @Test
    fun nothingLeftSaysClear() {
        val done = Greeting.build(t(15), 0, listOf(ev("Done", t(9), t(10))))
        assertEquals(listOf<DayClause>(DayClause.Clear), done.clauses)
        val empty = Greeting.build(t(15), 0, emptyList())
        assertEquals(listOf<DayClause>(DayClause.Clear), empty.clauses)
    }

    @Test
    fun noWaitingMeansOneClause() {
        val one = Greeting.build(t(9), 0, listOf(ev("A", t(11), t(12))))
        assertEquals(1, one.clauses.size)
        val two = Greeting.build(t(9), 2, listOf(ev("A", t(11), t(12))))
        assertEquals(2, two.clauses.size)
        assertEquals(DayClause.Waiting(2), two.clauses.first())
    }

    @Test
    fun unsortedAndOverlappingEventsAreHandled() {
        val model = Greeting.build(
            now = t(12),
            waitingCount = 0,
            events = listOf(ev("Later", t(16), t(17)), ev("Soon", t(13), t(14))),
        )
        assertEquals(listOf<DayClause>(DayClause.Free(t(12), t(13))), model.clauses)
    }
}
