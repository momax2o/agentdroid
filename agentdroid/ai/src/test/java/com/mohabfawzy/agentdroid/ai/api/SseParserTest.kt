package com.mohabfawzy.agentdroid.ai.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseParserTest {
    private fun SseParser.feedAll(vararg lines: String): List<SseEvent> = lines.mapNotNull { feed(it) }

    @Test
    fun parsesEventAndData() {
        val events = SseParser().feedAll("event: ping", "data: {\"type\":\"ping\"}", "")
        assertEquals(listOf(SseEvent("ping", "{\"type\":\"ping\"}")), events)
    }

    @Test
    fun joinsMultipleDataLines() {
        val events = SseParser().feedAll("event: x", "data: one", "data: two", "data:three", "")
        assertEquals(listOf(SseEvent("x", "one\ntwo\nthree")), events)
    }

    @Test
    fun ignoresComments() {
        val events = SseParser().feedAll(": keep-alive", "event: x", ": another", "data: a", "")
        assertEquals(listOf(SseEvent("x", "a")), events)
    }

    @Test
    fun stripsOneLeadingSpace() {
        val events = SseParser().feedAll("data:  two spaces", "")
        assertEquals(listOf(SseEvent(null, " two spaces")), events)
    }

    @Test
    fun blankLineWithoutDataDispatchesNothing() {
        val parser = SseParser()
        assertNull(parser.feed("event: lonely"))
        assertNull(parser.feed(""))
        // The unused event name must not leak into the next event.
        assertNull(parser.feed("data: next"))
        assertEquals(SseEvent(null, "next"), parser.feed(""))
    }
}
