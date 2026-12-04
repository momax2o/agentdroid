package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelCatalogTest {
    private fun cost(model: String, usage: Usage) = ModelCatalog.costUsd(model, usage)!!

    @Test
    fun fourModelsInOrder() {
        assertEquals(
            listOf("claude-fable-5-2", "claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"),
            ModelCatalog.all.map { it.id },
        )
        assertEquals("claude-opus-5-5", ModelCatalog.DEFAULT)
        assertNotNull(ModelCatalog.find(ModelCatalog.DEFAULT))
        assertNull(ModelCatalog.find("nope"))
    }

    @Test
    fun pricesMatchR22() {
        val prices = ModelCatalog.all.associate { it.id to Triple(it.inputPerM, it.outputPerM, it.cacheReadPerM) }
        assertEquals(Triple(8.0, 40.0, 0.20), prices["claude-fable-5-2"])
        assertEquals(Triple(4.0, 20.0, 0.20), prices["claude-opus-5-5"])
        assertEquals(Triple(2.0, 10.0, 0.10), prices["claude-sonnet-5-5"])
        assertEquals(Triple(0.10, 0.50, 0.01), prices["claude-haiku-5-5"])
    }

    @Test
    fun opusCost() {
        assertEquals(24.0, cost("claude-opus-5-5", Usage(input = 1_000_000, output = 1_000_000)), 1e-9)
    }

    @Test
    fun cacheReadUsesTheCacheReadPrice() {
        assertEquals(0.20, cost("claude-opus-5-5", Usage(cacheRead = 1_000_000)), 1e-9)
    }

    @Test
    fun cacheWriteIsOnePointTwoFiveTimesInput() {
        assertEquals(5.0, cost("claude-opus-5-5", Usage(cacheWrite = 1_000_000)), 1e-9)
        assertEquals(2.5, cost("claude-sonnet-5-5", Usage(cacheWrite = 1_000_000)), 1e-9)
    }

    @Test
    fun haikuHighTierAbove100k() {
        // 100,000 prompt tokens is still the low tier.
        assertEquals(0.01 + 0.5, cost("claude-haiku-5-5", Usage(input = 100_000, output = 1_000_000)), 1e-9)
        // 100,001 flips the whole request to the high tier: $0.50 in, $2.50 out.
        assertEquals(0.5 * 100_001 / 1e6 + 2.5, cost("claude-haiku-5-5", Usage(input = 100_001, output = 1_000_000)), 1e-9)
        // Cache tokens count toward the prompt size.
        assertEquals(2.5 + 0.05 * 0.2, cost("claude-haiku-5-5", Usage(output = 1_000_000, cacheRead = 200_000)), 1e-9)
    }

    @Test
    fun unknownModelIsUnpriced() {
        assertNull(ModelCatalog.costUsd("claude-opus-4-8", Usage(input = 1)))
    }

    @Test
    fun onlyHaikuLacksFallbacks() {
        assertEquals(
            mapOf("claude-fable-5-2" to true, "claude-opus-5-5" to true, "claude-sonnet-5-5" to true, "claude-haiku-5-5" to false),
            ModelCatalog.all.associate { it.id to it.supportsFallbacks },
        )
    }
}
