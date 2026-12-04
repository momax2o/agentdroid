package com.mohabfawzy.agentdroid.ai.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatDataSerializationTest {
    // The chat file is read with the same settings as the home data file.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private val plan = listOf(
        PlanRow(PlanStep.OpenApp("t1", "Clock", "com.android.deskclock"), checked = true, outcome = StepOutcome.Opened),
        PlanRow(PlanStep.Call("t2", "Sam", "+201001234567"), checked = true),
        PlanRow(
            PlanStep.Message("t3", "Sam", "+201001234567", "201001234567", "On my way", MessageChannel.WhatsApp),
            checked = false,
            outcome = StepOutcome.Skipped,
        ),
        PlanRow(PlanStep.Alarm("t4", 7, 0, "Gym"), checked = true, outcome = StepOutcome.Done),
        PlanRow(PlanStep.Timer("t5", 600, null), checked = true),
        PlanRow(PlanStep.Event("t6", "Dentist", 1_000L, 2_000L, "Clinic"), checked = true),
        PlanRow(
            PlanStep.Unresolved("t7", "send_message", UnresolvedReason.SeveralContacts, "Sam", listOf("Sam A", "Sam B")),
            checked = false,
        ),
    )

    private val conversation = Conversation(
        id = "c1",
        promptVersion = 1,
        startedAtMillis = 10,
        lastAtMillis = 20,
        api = listOf(
            obj("""{"role":"user","content":[{"type":"text","text":"Set an alarm"}]}"""),
            obj("""{"role":"assistant","content":[{"type":"mystery_block","foo":1,"nested":{"a":[1,2,null]}}]}"""),
        ),
        turns = listOf(
            ChatTurn("u1", 10, "Set an alarm", viaVoice = true, answer = "Done.", status = TurnStatus.Done,
                plan = plan, planPhase = PlanPhase.Proposed),
            ChatTurn("u2", 15, "Again", viaVoice = false, status = TurnStatus.Failed, error = AiError.RateLimited(7)),
            ChatTurn("u3", 16, "No", viaVoice = false, status = TurnStatus.Failed, error = AiError.Permission(null)),
            ChatTurn("u4", 17, "Hmm", viaVoice = false, status = TurnStatus.Refused, error = AiError.Refused),
        ),
        pendingToolResults = listOf(obj("""{"type":"tool_result","tool_use_id":"t1","content":"ok"}""")),
    )

    @Test
    fun roundTripsConversationWithRawJsonAndPlanSteps() {
        val data = ChatData(
            conversations = listOf(conversation),
            usage = listOf(UsageRow("2026-12", "claude-opus-5-5", Usage(1, 2, 3, 4))),
        )
        val text = json.encodeToString(ChatData.serializer(), data)
        assertEquals(data, json.decodeFromString(ChatData.serializer(), text))
    }

    @Test
    fun unknownFieldsIgnored() {
        val text = """
            {"schemaVersion":1,"future":true,"conversations":[{"id":"c1","promptVersion":1,"startedAtMillis":1,
            "lastAtMillis":2,"extra":[1],"turns":[{"id":"u1","atMillis":1,"userText":"hi","viaVoice":false,
            "status":"Done","error":{"type":"rate_limited","retryAfterSeconds":3,"more":"x"},
            "plan":[{"step":{"type":"alarm","toolUseId":"t","hour":7,"minute":5,"label":null,"later":1},"checked":true,"z":0}]}]}],
            "usage":[]}
        """.trimIndent()
        val data = json.decodeFromString(ChatData.serializer(), text)
        val turn = data.conversations.single().turns.single()
        assertEquals(AiError.RateLimited(3), turn.error)
        assertEquals(PlanStep.Alarm("t", 7, 5, null), turn.plan.single().step)
        assertEquals(1, data.schemaVersion)
    }

    @Test
    fun usageAdds() {
        assertEquals(Usage(11, 22, 33, 44), Usage(1, 2, 3, 4) + Usage(10, 20, 30, 40))
    }
}
