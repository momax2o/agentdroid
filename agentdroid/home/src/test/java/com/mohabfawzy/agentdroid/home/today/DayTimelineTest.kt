package com.mohabfawzy.agentdroid.home.today

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayTimelineTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun ev(title: String, from: LocalTime, to: LocalTime) = TimedEvent(title, from, to)

    @Test
    fun overlappingMeetingsMerge() {
        val model = DayTimeline.build(
            t(9),
            listOf(ev("A", t(10), t(11)), ev("B", t(10, 30), t(11, 30))),
        )
        val meetings = model.segments.filterIsInstance<Segment.Meeting>()
        assertEquals(1, meetings.size)
        assertEquals(t(10), meetings[0].from)
        assertEquals(t(11, 30), meetings[0].to)
        assertEquals(listOf("A", "B"), meetings[0].titles)
    }

    @Test
    fun gapsBecomeFree() {
        val model = DayTimeline.build(
            t(9),
            listOf(
                ev("A", t(9), t(10)),
                ev("B", t(10, 20), t(11)),   // 20-minute gap: not free
                ev("C", t(11, 30), t(12)),   // 30-minute gap: free
                ev("D", t(14), t(15)),       // 2-hour gap: free
            ),
        )
        val free = model.segments.filterIsInstance<Segment.Free>()
        assertEquals(listOf(Segment.Free(t(11), t(11, 30)), Segment.Free(t(12), t(14))), free)
        // Free blocks sit between meetings, in time order.
        assertEquals(
            listOf("M", "M", "F", "M", "F", "M"),
            model.segments.map { if (it is Segment.Meeting) "M" else "F" },
        )
    }

    @Test
    fun windowExtendsForEarlyEvent() {
        val model = DayTimeline.build(t(9), listOf(ev("Early", t(7), t(7, 30))))
        assertEquals(t(7), model.start)
        assertEquals(t(20), model.end)
        val late = DayTimeline.build(t(9), listOf(ev("Late", t(21), t(22))))
        assertEquals(t(8), late.start)
        assertEquals(t(22), late.end)
    }

    @Test
    fun sentenceAfterLastEventIsClear() {
        val model = DayTimeline.build(t(15), listOf(ev("A", t(9), t(10))))
        assertEquals(DayClause.Clear, model.sentence)
        assertNull(model.nextInMinutes)
    }

    @Test
    fun sentenceIsNowInsideAndNextBefore() {
        val inside = DayTimeline.build(t(9, 30), listOf(ev("A", t(9), t(10)), ev("B", t(11), t(12))))
        assertEquals(DayClause.Now("A", t(10)), inside.sentence)
        val before = DayTimeline.build(t(8), listOf(ev("A", t(9), t(10))))
        assertEquals(DayClause.Next("A", t(9)), before.sentence)
    }

    @Test
    fun nextInMinutes() {
        val model = DayTimeline.build(t(9, 41), listOf(ev("Design review", t(11), t(12))))
        assertEquals(79, model.nextInMinutes)
        assertEquals(DayClause.Next("Design review", t(11)), model.sentence)
    }
}
