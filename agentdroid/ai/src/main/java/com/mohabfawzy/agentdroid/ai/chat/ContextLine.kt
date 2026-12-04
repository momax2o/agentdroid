package com.mohabfawzy.agentdroid.ai.chat

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_AND_TIME = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH)
private val OFFSET = DateTimeFormatter.ofPattern("xxx", Locale.ENGLISH)

/**
 * The owner's local time as one line, sent inside each user message (never in the system prompt, so the
 * cached prefix stays the same). Example: "Owner's local time: Friday 4 December 2026, 21:14
 * (Africa/Cairo, UTC+02:00)."
 */
fun contextLine(nowMillis: Long, zone: ZoneId): String {
    val local = Instant.ofEpochMilli(nowMillis).atZone(zone)
    return "Owner's local time: ${DAY_AND_TIME.format(local)} (${zone.id}, UTC${OFFSET.format(local)})."
}
