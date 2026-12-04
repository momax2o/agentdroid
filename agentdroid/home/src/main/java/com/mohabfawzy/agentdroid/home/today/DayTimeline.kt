package com.mohabfawzy.agentdroid.home.today

import java.time.Duration
import java.time.LocalTime

sealed interface Segment {
    val from: LocalTime
    val to: LocalTime

    data class Meeting(override val from: LocalTime, override val to: LocalTime, val titles: List<String>) : Segment
    data class Free(override val from: LocalTime, override val to: LocalTime) : Segment
}

/**
 * [segments] are in time order: merged meetings, and a Free block wherever two of them
 * are at least 30 minutes apart. [sentence] is Next, Now or Clear.
 */
data class TimelineModel(
    val start: LocalTime,
    val end: LocalTime,
    val now: LocalTime,
    val segments: List<Segment>,
    val sentence: DayClause,
    val nextInMinutes: Int?,
)

object DayTimeline {
    private val MinFree = Duration.ofMinutes(30)

    fun build(
        now: LocalTime,
        events: List<TimedEvent>,
        dayStart: LocalTime = LocalTime.of(8, 0),
        dayEnd: LocalTime = LocalTime.of(20, 0),
    ): TimelineModel {
        val sorted = events.sortedBy { it.start }
        val start = minOf(dayStart, sorted.minOfOrNull { it.start } ?: dayStart)
        val end = maxOf(dayEnd, sorted.maxOfOrNull { it.end } ?: dayEnd)

        val blocks = mergeEvents(sorted)
        val segments = ArrayList<Segment>()
        blocks.forEachIndexed { i, block ->
            if (i > 0 && Duration.between(blocks[i - 1].end, block.start) >= MinFree) {
                segments += Segment.Free(blocks[i - 1].end, block.start)
            }
            segments += Segment.Meeting(block.start, block.end, block.titles)
        }

        val upcoming = sorted.firstOrNull { it.start > now }
        val current = currentEvent(now, sorted)
        val sentence = when {
            current != null -> DayClause.Now(current.title, current.end)
            upcoming != null -> DayClause.Next(upcoming.title, upcoming.start)
            else -> DayClause.Clear
        }
        return TimelineModel(
            start = start,
            end = end,
            now = now,
            segments = segments,
            sentence = sentence,
            nextInMinutes = upcoming?.let { Duration.between(now, it.start).toMinutes().toInt() },
        )
    }
}
