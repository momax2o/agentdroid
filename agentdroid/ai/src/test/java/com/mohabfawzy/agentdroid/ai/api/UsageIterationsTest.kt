package com.mohabfawzy.agentdroid.ai.api

import com.mohabfawzy.agentdroid.ai.model.ModelUsage
import com.mohabfawzy.agentdroid.ai.model.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** F10: a fallback turn is billed per attempt, to the model that ran it. */
class UsageIterationsTest {
    private fun finished(name: String, requested: String? = null): com.mohabfawzy.agentdroid.ai.model.AssembledMessage {
        val assembler = MessageAssembler(requested)
        Fixtures.events(name).forEach(assembler::accept)
        return assembler.finish()
    }

    @Test
    fun decoderReadsIterations() {
        val delta = Fixtures.events("fallback_iterations").filterIsInstance<StreamEvent.MessageDelta>().single()
        assertEquals(20L, delta.outputTokens)
        assertEquals(
            listOf(
                UsageIteration(null, Usage(1200, 8, 0, 800), "message"),
                UsageIteration("claude-opus-5-5", Usage(1200, 20, 0, 800), "fallback_message"),
            ),
            delta.iterations,
        )
    }

    @Test
    fun streamsWithoutIterationsDecodeAsNull() {
        val delta = Fixtures.events("text_only").filterIsInstance<StreamEvent.MessageDelta>().single()
        assertNull(delta.iterations)
    }

    @Test
    fun fallbackTurnIsPricedPerModelThatRan() {
        val message = finished("fallback_iterations", requested = "claude-fable-5-2")
        assertEquals(
            listOf(
                ModelUsage("claude-fable-5-2", Usage(1200, 8, 0, 800)),
                ModelUsage("claude-opus-5-5", Usage(1200, 20, 0, 800)),
            ),
            message.usageByModel,
        )
        // The turn's total is the sum of its attempts, not the last attempt alone.
        assertEquals(Usage(2400, 28, 0, 1600), message.usage)

        val cost = message.usageByModel.sumOf { ModelCatalog.costUsd(it.model, it.usage)!! }
        val fable = (1200 * 8.0 + 8 * 40.0 + 800 * 0.20) / 1e6
        val opus = (1200 * 4.0 + 20 * 20.0 + 800 * 0.20) / 1e6
        assertEquals(fable + opus, cost, 1e-12)
    }

    @Test
    fun withoutIterationsTheTopLevelUsageAppliesToTheAnsweringModel() {
        val message = finished("text_only")
        assertEquals(listOf(ModelUsage("claude-opus-5-5", Usage(1200, 42, 0, 800))), message.usageByModel)
        assertTrue(message.perModelUsage.isEmpty())
    }

    @Test
    fun twoIterationsOfOneModelAreSummed() {
        val assembler = MessageAssembler()
        assembler.accept(StreamEvent.MessageStart("claude-opus-5-5", Usage(10, 1, 0, 0)))
        assembler.accept(
            StreamEvent.MessageDelta(
                "end_turn", 5,
                iterations = listOf(
                    UsageIteration("claude-opus-5-5", Usage(10, 2, 0, 0)),
                    UsageIteration("claude-opus-5-5", Usage(10, 3, 0, 4)),
                    UsageIteration(null, Usage(1, 1, 1, 1)),
                ),
            ),
        )
        val message = assembler.finish()
        // An entry with no model belongs to the model that answered.
        assertEquals(listOf(ModelUsage("claude-opus-5-5", Usage(21, 6, 1, 5))), message.usageByModel)
    }

    @Test
    fun aModelLessFirstEntryIsBilledToTheRequestedModelNotMessageStarts() {
        // The requested model declined before output, so message_start names the fallback model.
        val assembler = MessageAssembler(requestedModel = "claude-fable-5-2")
        assembler.accept(StreamEvent.MessageStart("claude-opus-5-5", Usage(10, 1, 0, 0)))
        assembler.accept(
            StreamEvent.MessageDelta(
                "end_turn", 7,
                iterations = listOf(
                    UsageIteration(null, Usage(10, 2, 0, 0), "message"),
                    UsageIteration("claude-opus-5-5", Usage(10, 5, 0, 0), "fallback_message"),
                ),
            ),
        )
        assertEquals(
            listOf(ModelUsage("claude-fable-5-2", Usage(10, 2, 0, 0)), ModelUsage("claude-opus-5-5", Usage(10, 5, 0, 0))),
            assembler.finish().usageByModel,
        )
    }

    @Test
    fun usageSoFarIsNullBeforeMessageStartAndKeepsTheStartCountAfter() {
        val assembler = MessageAssembler()
        assertNull(assembler.usageSoFar())
        assembler.accept(StreamEvent.MessageStart("claude-opus-5-5", Usage(1200, 1, 0, 800)))
        assertEquals(Usage(1200, 1, 0, 800), assembler.usageSoFar())
    }
}
