package com.mohabfawzy.agentdroid.ai.chat

import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.ai.model.UsageRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageSummaryTest {
    @Test
    fun sumsOnlyThisMonth() {
        val rows = listOf(
            UsageRow("2026-12", "claude-opus-5-5", Usage(input = 1_000, output = 500)),
            UsageRow("2026-12", "claude-sonnet-5-5", Usage(input = 200, output = 100, cacheRead = 50)),
            UsageRow("2026-11", "claude-opus-5-5", Usage(input = 9_999_999)),
        )
        val summary = summarizeUsage(rows, "2026-12")
        assertEquals(1_850L, summary.tokens)
    }

    @Test
    fun pricesKnownModels() {
        // Opus 5.5: $4 in / $20 out per million. 1M in + 100K out = 4.00 + 2.00.
        val rows = listOf(UsageRow("2026-12", "claude-opus-5-5", Usage(input = 1_000_000, output = 100_000)))
        val summary = summarizeUsage(rows, "2026-12")
        assertEquals(6.0, summary.costUsd, 0.0001)
        assertFalse(summary.unpriced)
    }

    @Test
    fun unknownModelMarksUnpriced() {
        val rows = listOf(
            UsageRow("2026-12", "claude-opus-5-5", Usage(input = 1_000_000)),
            UsageRow("2026-12", "some-fallback-model", Usage(input = 10, output = 10)),
        )
        val summary = summarizeUsage(rows, "2026-12")
        assertTrue(summary.unpriced)
        assertEquals("tokens still counted", 1_000_020L, summary.tokens)
        assertEquals("cost is the priced part only", 4.0, summary.costUsd, 0.0001)
    }

    @Test
    fun emptyMonthIsZeroAndPriced() {
        val summary = summarizeUsage(emptyList(), "2026-12")
        assertEquals(UsageSummary(0, 0.0, false), summary)
    }
}
