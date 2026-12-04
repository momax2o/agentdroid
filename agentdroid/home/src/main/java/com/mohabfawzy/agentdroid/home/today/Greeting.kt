package com.mohabfawzy.agentdroid.home.today

import java.time.Duration
import java.time.LocalTime

/** A calendar event on today, as the times of day it covers. */
data class TimedEvent(val title: String, val start: LocalTime, val end: LocalTime)

/** 05:00-11:59, 12:00-16:59, 17:00-21:59, else. */
enum class Salutation { Morning, Afternoon, Evening, Night }

sealed interface DayClause {
    data class Waiting(val count: Int) : DayClause
    data class Free(val from: LocalTime, val to: LocalTime) : DayClause
    data class Next(val title: String, val at: LocalTime) : DayClause
    data class Now(val title: String, val until: LocalTime) : DayClause
    data object Clear : DayClause
}

/** One or two clauses after the salutation. */
data class GreetingModel(val salutation: Salutation, val clauses: List<DayClause>)

/**
 * Today's greeting, built from local templates: the time of day, the waiting count and
 * the calendar. No AI call.
 */
object Greeting {
    private val FreeWindowStart = LocalTime.of(8, 0)
    private val FreeWindowEnd = LocalTime.of(20, 0)
    private val MinFree = Duration.ofMinutes(60)
    private val FreeHorizon = Duration.ofHours(3)

    fun build(now: LocalTime, waitingCount: Int, events: List<TimedEvent>): GreetingModel {
        val clauses = buildList {
            if (waitingCount > 0) add(DayClause.Waiting(waitingCount))
            add(calendarClause(now, events))
        }
        return GreetingModel(salutation(now), clauses)
    }

    fun salutation(now: LocalTime): Salutation = when {
        now >= LocalTime.of(5, 0) && now < LocalTime.NOON -> Salutation.Morning
        now >= LocalTime.NOON && now < LocalTime.of(17, 0) -> Salutation.Afternoon
        now >= LocalTime.of(17, 0) && now < LocalTime.of(22, 0) -> Salutation.Evening
        else -> Salutation.Night
    }

    /** The first that applies: Now, Free, Next, Clear. */
    private fun calendarClause(now: LocalTime, events: List<TimedEvent>): DayClause {
        val sorted = events.sortedBy { it.start }
        currentEvent(now, sorted)?.let { return DayClause.Now(it.title, it.end) }
        freeGap(now, sorted)?.let { return DayClause.Free(it.first, it.second) }
        sorted.firstOrNull { it.start > now }?.let { return DayClause.Next(it.title, it.start) }
        return DayClause.Clear
    }

    /**
     * The first gap of at least 60 minutes that ends at an event, between max(now, 08:00)
     * and 20:00, if it starts within 3 hours. Time after the last event is not a gap:
     * that is "the rest of today is clear".
     */
    private fun freeGap(now: LocalTime, sortedEvents: List<TimedEvent>): Pair<LocalTime, LocalTime>? {
        var cursor = maxOf(now, FreeWindowStart)
        for (block in mergeEvents(sortedEvents)) {
            if (cursor >= FreeWindowEnd) break
            if (block.end <= cursor) continue
            if (block.start > cursor) {
                val gapEnd = minOf(block.start, FreeWindowEnd)
                if (Duration.between(cursor, gapEnd) >= MinFree) {
                    return if (Duration.between(now, cursor) <= FreeHorizon) cursor to gapEnd else null
                }
            }
            cursor = maxOf(cursor, block.end)
        }
        return null
    }
}

/** The event that spans [now] (starts at or before it, ends after it), the earliest to start. */
internal fun currentEvent(now: LocalTime, sortedEvents: List<TimedEvent>): TimedEvent? =
    sortedEvents.firstOrNull { it.start <= now && now < it.end }

/** Events that overlap each other as one block, with every title, in time order. */
internal data class MergedBlock(val start: LocalTime, val end: LocalTime, val titles: List<String>)

internal fun mergeEvents(sortedEvents: List<TimedEvent>): List<MergedBlock> {
    val out = ArrayList<MergedBlock>()
    for (e in sortedEvents) {
        val last = out.lastOrNull()
        if (last != null && e.start < last.end) {
            out[out.lastIndex] = MergedBlock(last.start, maxOf(last.end, e.end), last.titles + e.title)
        } else {
            out += MergedBlock(e.start, e.end, listOf(e.title))
        }
    }
    return out
}
