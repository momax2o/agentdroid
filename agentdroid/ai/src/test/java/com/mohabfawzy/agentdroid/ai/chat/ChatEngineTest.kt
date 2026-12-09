package com.mohabfawzy.agentdroid.ai.chat

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.ai.api.EchoRule
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AppMatch
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import com.mohabfawzy.agentdroid.ai.model.AssembledMessage
import com.mohabfawzy.agentdroid.ai.model.CallIntent
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.ChatTurn
import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactNumber
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.Conversation
import com.mohabfawzy.agentdroid.ai.model.ModelUsage
import com.mohabfawzy.agentdroid.ai.model.PlanExecutor
import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.ai.model.UsageRow
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.store.ChatStore
import com.mohabfawzy.agentdroid.ai.store.SecretCipher
import com.mohabfawzy.agentdroid.ai.tools.PlanBuilder
import com.mohabfawzy.agentdroid.ai.tools.ToolCatalog
import com.mohabfawzy.agentdroid.ai.tools.toolResult
import com.mohabfawzy.agentdroid.data.AiSettings
import java.io.File
import java.security.GeneralSecurityException
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The engine runs on an unconfined scope over an in-memory [DataStore], so every launched action
 * runs to its first real suspension (a scripted gate) before the call returns: no test waits on a clock.
 */
@RunWith(RobolectricTestRunner::class)
class ChatEngineTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val fixedNow = ZonedDateTime.of(2026, 12, 4, 21, 14, 0, 0, cairo).toInstant().toEpochMilli()
    private val minute = 60_000L
    private val validKey = "test-key-not-real-0123"
    private val opus = "claude-opus-5-5"

    private var nowMs = fixedNow
    private var zone = cairo
    private var ids = 0

    private class FakeStore : DataStore<ChatData> {
        private val state = MutableStateFlow(ChatData())
        override val data: Flow<ChatData> = state

        /** Writes from now on; the one at this 1-based position throws (0 = never). */
        var failWrite = 0
        private var writes = 0
        fun failNthWriteFromNow(n: Int) { writes = 0; failWrite = n }

        override suspend fun updateData(transform: suspend (t: ChatData) -> ChatData): ChatData {
            writes++
            if (failWrite != 0 && writes == failWrite) throw java.io.IOException("disk full")
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    /** XORs with a fixed byte; [locked] makes every decrypt fail like a locked Keystore. */
    private class SwitchCipher : SecretCipher {
        var locked = false
        override fun encrypt(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun decrypt(blob: ByteArray): ByteArray {
            if (locked) throw GeneralSecurityException()
            return blob.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
        override fun discardKey() = Unit
    }

    private sealed interface Step {
        data class Emit(val event: AiEvent) : Step
        class Gate : Step {
            val gate = CompletableDeferred<Unit>()
        }
    }

    private class ScriptedProvider : AiProvider {
        val requests = mutableListOf<ChatRequest>()
        private val scripts = ArrayDeque<List<Step>>()
        var throwOnStream = false

        fun script(vararg steps: Step) {
            scripts += steps.toList()
        }

        override fun stream(request: ChatRequest): Flow<AiEvent> = flow {
            requests += request
            if (throwOnStream) throw IllegalStateException("provider exploded")
            val steps = scripts.removeFirstOrNull() ?: error("no script for request ${requests.size}")
            for (step in steps) when (step) {
                is Step.Emit -> emit(step.event)
                is Step.Gate -> step.gate.await()
            }
        }
    }

    private class FakeExecutor : PlanExecutor {
        val calls = mutableListOf<String>()
        val opened = mutableListOf<PlanStep>()
        var openOutcome = StepOutcome.Opened
        var silentOutcome = StepOutcome.Done
        override suspend fun runSilent(step: PlanStep): StepOutcome {
            calls += "runSilent:${step.toolUseId}"
            return silentOutcome
        }
        override suspend fun open(step: PlanStep): StepOutcome {
            calls += "open:${step.toolUseId}"
            opened += step
            return openOutcome
        }
        override fun whatsAppPackage(): String? = "com.whatsapp"
    }

    private lateinit var cipher: SwitchCipher
    private lateinit var keys: ApiKeyStore
    private lateinit var fakeStore: FakeStore
    private lateinit var chatStore: ChatStore
    private lateinit var provider: ScriptedProvider
    private lateinit var executor: FakeExecutor
    private lateinit var engine: ChatEngine
    private val settings = MutableStateFlow(AiSettings(model = opus))
    private val contacts = mutableMapOf<String, ContactMatch>()
    private val apps = mutableMapOf<String, AppMatch>()
    private val scopes = mutableListOf<Job>()

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        cipher = SwitchCipher()
        keys = ApiKeyStore(context.getSharedPreferences("engine_secrets_${System.nanoTime()}", Context.MODE_PRIVATE), cipher)
        keys.save(validKey)
        fakeStore = FakeStore()
        chatStore = ChatStore(fakeStore)
        provider = ScriptedProvider()
        executor = FakeExecutor()
        apps["WhatsApp"] = AppMatch.One("WhatsApp", "com.whatsapp")
        apps["Maps"] = AppMatch.One("Maps", "com.maps")
        contacts["Sara"] = ContactMatch.One("Sara Ahmed", listOf(ContactNumber("+201001234567", "201001234567")))
        engine = newEngine(chatStore)
    }

    @After
    fun tearDown() {
        runBlocking { scopes.forEach { it.cancelAndJoin() } }
    }

    private fun newEngine(store: ChatStore): ChatEngine {
        val job = SupervisorJob().also { scopes += it }
        val planner = PlanBuilder(
            object : ContactResolver {
                override suspend fun resolve(name: String) = contacts[name] ?: ContactMatch.None
            },
            object : AppResolver {
                override suspend fun resolve(name: String) = apps[name] ?: AppMatch.None
            },
            { "com.whatsapp" },
            { zone },
        )
        return ChatEngine(
            provider = provider, store = store, keys = keys, settings = settings, planner = planner,
            executor = executor, scope = CoroutineScope(Dispatchers.Unconfined + job),
            now = { nowMs }, zone = { zone }, newId = { "id${++ids}" },
        )
    }

    // ---------- helpers ----------

    private fun obj(json: String) = Json.parseToJsonElement(json) as JsonObject
    private fun text(t: String) = buildJsonObject { put("type", "text"); put("text", t) }
    private fun toolUse(id: String, name: String, input: String) =
        obj("""{"type":"tool_use","id":"$id","name":"$name","input":$input}""")
    private val openWhatsApp = """{"app_name":"WhatsApp"}"""
    private val openMaps = """{"app_name":"Maps"}"""
    private val alarm = """{"time":"07:00","label":"gym"}"""

    private fun msg(
        content: List<JsonObject>,
        stop: String? = "end_turn",
        model: String = opus,
        usage: Usage = Usage(10, 5),
        broken: Set<String> = emptySet(),
        perModel: List<ModelUsage> = emptyList(),
    ) = AssembledMessage(model, content, stop, usage, broken, perModel)

    private fun started(model: String = opus, usage: Usage = Usage(10, 1)) = Step.Emit(AiEvent.Started(model, usage))
    private fun delta(t: String) = Step.Emit(AiEvent.TextDelta(t))
    private fun completed(m: AssembledMessage) = Step.Emit(AiEvent.Completed(m))
    private fun failed(e: AiError, usage: Usage? = null) = Step.Emit(AiEvent.Failed(e, usage))

    /** One full successful answer. */
    private fun answer(t: String) {
        provider.script(started(), delta(t), completed(msg(listOf(text(t)))))
    }

    private fun data() = runBlocking { chatStore.data.first() }
    private fun conv(): Conversation = data().conversations.last()
    private fun lastTurn(): ChatTurn = conv().turns.last()
    private fun role(m: JsonObject) = m["role"]!!.jsonPrimitive.content
    private fun content(m: JsonObject) = m["content"]!!.jsonArray.map { it as JsonObject }
    private fun type(b: JsonObject) = b["type"]!!.jsonPrimitive.content
    private fun lastRequestMessages() = provider.requests.last().messages

    /** Sends and returns the new turn. */
    private fun say(t: String): ChatTurn {
        assertTrue(engine.send(t, viaVoice = false))
        return lastTurn()
    }

    /** A turn whose plan is proposed: open WhatsApp, set an alarm, open Maps. */
    private fun proposePlan(): ChatTurn {
        provider.script(
            started(),
            completed(
                msg(
                    listOf(
                        text("On it"),
                        toolUse("t1", "open_app", openWhatsApp),
                        toolUse("t2", "set_alarm", alarm),
                        toolUse("t3", "open_app", openMaps),
                    ),
                    stop = "tool_use",
                ),
            ),
        )
        return say("plan my morning")
    }

    // ---------- contextLine ----------

    @Test
    fun contextLineNamesLocalTimeAndZone() {
        assertEquals(
            "Owner's local time: Friday 4 December 2026, 21:14 (Africa/Cairo, UTC+02:00).",
            contextLine(fixedNow, cairo),
        )
        assertEquals(
            "Owner's local time: Friday 4 December 2026, 19:14 (UTC, UTC+00:00).",
            contextLine(fixedNow, ZoneId.of("UTC")),
        )
        assertEquals(
            "Owner's local time: Saturday 5 December 2026, 00:44 (Asia/Kolkata, UTC+05:30).",
            contextLine(fixedNow, ZoneId.of("Asia/Kolkata")),
        )
    }

    // ---------- normal flow ----------

    @Test
    fun commitsUserAndAssistantOnlyOnSuccess() {
        val gate = Step.Gate()
        provider.script(started(), delta("Hel"), gate, delta("lo"), completed(msg(listOf(text("Hello")))))
        assertTrue(engine.send("hi there", viaVoice = true))

        // Mid-stream: shown in memory only; the stored turn and the API log are untouched.
        assertTrue(engine.state.value.busy)
        assertEquals("Hel", engine.state.value.conversations.last().turns.last().answer)
        assertEquals("", lastTurn().answer)
        assertEquals(TurnStatus.Streaming, lastTurn().status)
        assertTrue(conv().api.isEmpty())

        gate.gate.complete(Unit)

        val c = conv()
        assertEquals(listOf("user", "assistant"), c.api.map(::role))
        assertEquals(listOf("text", "text"), content(c.api[0]).map(::type))
        assertEquals("hi there", content(c.api[0]).last()["text"]!!.jsonPrimitive.content)
        assertEquals(listOf(text("Hello")), content(c.api[1]))
        val turn = c.turns.single()
        assertEquals(TurnStatus.Done, turn.status)
        assertEquals("Hello", turn.answer)
        assertEquals("hi there", turn.userText)
        assertTrue(turn.viaVoice)
        assertEquals(fixedNow, c.lastAtMillis)
        assertFalse(engine.state.value.busy)
        assertTrue(engine.state.value.loaded)
    }

    @Test
    fun requestCarriesTheSettingsModelPromptAndTools() {
        settings.value = AiSettings(model = "claude-sonnet-5-5")
        answer("ok")
        say("hello")
        val request = provider.requests.single()
        assertEquals("claude-sonnet-5-5", request.model)
        assertEquals(ToolCatalog.systemPrompt, request.system)
        assertEquals(ToolCatalog.tools, request.tools)
    }

    @Test
    fun contextBlockCarriesLocalTimeAndZone() {
        answer("ok")
        say("what time is it")
        val blocks = content(lastRequestMessages().last())
        assertEquals(contextLine(fixedNow, cairo), blocks[blocks.size - 2]["text"]!!.jsonPrimitive.content)
        assertEquals("what time is it", blocks.last()["text"]!!.jsonPrimitive.content)
        // The time is in the user message, never in the system prompt.
        assertFalse(provider.requests.single().system.contains("Owner's local time"))
    }

    @Test
    fun historyIsAppendOnly() {
        answer("one")
        say("first")
        nowMs += minute
        answer("two")
        say("second")
        nowMs += minute
        answer("three")
        say("third")

        val r = provider.requests
        assertEquals(3, r.size)
        assertEquals(listOf("user"), r[0].messages.map(::role))
        assertEquals(listOf("user", "assistant", "user"), r[1].messages.map(::role))
        assertEquals(r[0].messages, r[1].messages.take(1))
        assertEquals(r[1].messages, r[2].messages.take(r[1].messages.size))
        assertEquals(listOf("user", "assistant", "user", "assistant", "user"), r[2].messages.map(::role))
        // Each user message keeps its own local time, so an older prefix never changes.
        assertEquals(
            contextLine(fixedNow + minute, cairo),
            content(r[2].messages[2])[0]["text"]!!.jsonPrimitive.content,
        )
    }

    // ---------- cancel, refusal, fallback ----------

    @Test
    fun cancelMidStreamCommitsNothingAndMarksStopped() {
        val gate = Step.Gate()
        provider.script(started(opus, Usage(30, 1)), delta("partial answer"), gate)
        engine.send("long question", viaVoice = false)
        assertTrue(engine.state.value.busy)

        engine.cancel()

        val c = conv()
        assertTrue(c.api.isEmpty())
        assertEquals(TurnStatus.Stopped, c.turns.single().status)
        assertFalse(engine.state.value.busy)
        assertEquals(listOf(UsageRow("2026-12", opus, Usage(30, 1))), data().usage)
    }

    @Test
    fun cancelWhenIdleDoesNothing() {
        engine.cancel()
        assertTrue(data().conversations.isEmpty())
        assertFalse(engine.state.value.busy)
    }

    @Test
    fun sendAfterCancelSendsValidHistory() {
        answer("first answer")
        say("first question")
        nowMs += minute

        val gate = Step.Gate()
        provider.script(started(), delta("cancelled text"), gate)
        engine.send("second question", viaVoice = false)
        engine.cancel()
        nowMs += minute

        answer("third answer")
        say("third question")

        val messages = lastRequestMessages()
        assertEquals(listOf("user", "assistant", "user"), messages.map(::role))
        val everything = messages.toString()
        assertFalse(everything.contains("cancelled text"))
        assertFalse(everything.contains("second question"))
        // The cancelled turn stays on screen as Stopped, but never reaches the API log.
        assertEquals(
            listOf(TurnStatus.Done, TurnStatus.Stopped, TurnStatus.Done),
            conv().turns.map { it.status },
        )
    }

    @Test
    fun sendWhileInFlightCancelsTheFirstTurn() {
        val gate = Step.Gate()
        provider.script(started(opus, Usage(4, 0)), delta("never finished"), gate)
        engine.send("first", viaVoice = false)
        answer("second answer")
        assertTrue(engine.send("second", viaVoice = false))

        val turns = conv().turns
        assertEquals(listOf(TurnStatus.Stopped, TurnStatus.Done), turns.map { it.status })
        assertEquals(listOf("user", "assistant"), conv().api.map(::role))
        assertEquals("second", content(conv().api[0]).last()["text"]!!.jsonPrimitive.content)
        // The cancelled turn's 4 input tokens plus the answered turn's 10 in and 5 out.
        assertEquals(listOf(UsageRow("2026-12", opus, Usage(14, 5))), data().usage)
        assertFalse(engine.state.value.busy)
    }

    @Test
    fun refusalIsNotCommitted() {
        provider.script(
            started(),
            delta("I can"),
            completed(
                msg(listOf(text("I can't help"), toolUse("t1", "open_app", openWhatsApp)), stop = "refusal", usage = Usage(9, 3)),
            ),
        )
        say("something refused")
        val c = conv()
        val turn = c.turns.single()
        assertEquals(TurnStatus.Refused, turn.status)
        assertEquals("", turn.answer)
        assertEquals(AiError.Refused, turn.error)
        assertTrue(turn.plan.isEmpty())
        assertEquals(PlanPhase.None, turn.planPhase)
        assertTrue(c.api.isEmpty())
        assertTrue(c.pendingToolResults.isEmpty())
        assertTrue(executor.calls.isEmpty())
        // The tokens were spent, so they are counted.
        assertEquals(listOf(UsageRow("2026-12", opus, Usage(9, 3))), data().usage)
    }

    @Test
    fun fallbackTurnStoresEchoedContent() {
        val content = listOf(
            obj("""{"type":"thinking","thinking":"old model","signature":"s1"}"""),
            toolUse("t1", "open_app", openWhatsApp),
            obj("""{"type":"fallback","model":"claude-sonnet-5-5"}"""),
            text("From the fallback"),
            toolUse("t2", "set_alarm", alarm),
        )
        provider.script(started(), completed(msg(content, stop = "tool_use", model = "claude-sonnet-5-5")))
        say("do it")

        val stored = content(conv().api[1])
        assertEquals(EchoRule.forHistory(content), stored)
        assertEquals(listOf("fallback", "text", "tool_use"), stored.map(::type))
        assertFalse(conv().api.toString().contains("old model"))
    }

    @Test
    fun toolResultsOnlyForToolUsesThatSurviveEchoRule() {
        val content = listOf(
            toolUse("t1", "open_app", openWhatsApp), // before the fallback boundary: dropped from history
            obj("""{"type":"fallback","model":"claude-sonnet-5-5"}"""),
            toolUse("t2", "set_alarm", alarm),
        )
        provider.script(started(), completed(msg(content, stop = "tool_use")))
        val turn = say("do it")

        // The plan only has the call that is still in history.
        assertEquals(listOf("t2"), turn.plan.map { it.step.toolUseId })

        // The next request answers exactly the surviving tool_use: no tool_result for t1.
        engine.confirmPlan(turn.id)
        answer("done")
        nowMs += minute
        say("thanks")
        val blocks = content(lastRequestMessages().last())
        assertEquals(listOf("tool_result", "text", "text"), blocks.map(::type))
        assertEquals("t2", blocks[0]["tool_use_id"]!!.jsonPrimitive.content)
        assertFalse(lastRequestMessages().toString().contains("\"tool_use_id\":\"t1\""))
    }

    // ---------- errors and the key ----------

    @Test
    fun noKeyDoesNotCallProvider() {
        keys.remove()
        assertFalse(engine.send("hello", viaVoice = false))
        assertTrue(provider.requests.isEmpty())
        assertFalse(engine.state.value.hasKey)
        assertTrue(data().conversations.isEmpty())
    }

    @Test
    fun blankTextIsRefused() {
        assertFalse(engine.send("", viaVoice = false))
        assertFalse(engine.send("  \n ", viaVoice = true))
        assertTrue(provider.requests.isEmpty())
        assertTrue(data().conversations.isEmpty())
    }

    @Test
    fun lockedKeyShowsATryAgainErrorKeepsTheKeyAndNeverCallsTheProvider() {
        cipher.locked = true
        assertTrue(engine.send("hello", viaVoice = false))

        assertTrue(provider.requests.isEmpty())
        val turn = lastTurn()
        assertEquals(TurnStatus.Failed, turn.status)
        assertEquals(AiError.KeyLocked, turn.error)
        assertTrue(conv().api.isEmpty())
        // The key is still there: only a key that can never be decrypted is cleared.
        assertTrue(engine.state.value.hasKey)

        cipher.locked = false
        answer("back again")
        engine.retry(turn.id)
        assertEquals(1, provider.requests.size)
        assertEquals(listOf(TurnStatus.Done), conv().turns.map { it.status })
    }

    @Test
    fun failureRecordsUsageAndCommitsNothing() {
        provider.script(started(opus, Usage(20, 1)), delta("half"), failed(AiError.ProviderDown, Usage(20, 7)))
        say("hello")
        val c = conv()
        val turn = c.turns.single()
        assertEquals(TurnStatus.Failed, turn.status)
        assertEquals(AiError.ProviderDown, turn.error)
        assertTrue(c.api.isEmpty())
        assertEquals(listOf(UsageRow("2026-12", opus, Usage(20, 7))), data().usage)
        assertFalse(engine.state.value.busy)
    }

    @Test
    fun failureWithoutUsageRecordsNothing() {
        provider.script(failed(AiError.Offline, null))
        say("hello")
        assertEquals(AiError.Offline, lastTurn().error)
        assertTrue(data().usage.isEmpty())
    }

    @Test
    fun providerThatThrowsBecomesAFailedTurn() {
        provider.throwOnStream = true
        say("hello")
        val turn = lastTurn()
        assertEquals(TurnStatus.Failed, turn.status)
        assertEquals(AiError.ProviderDown, turn.error)
        assertTrue(conv().api.isEmpty())
        assertFalse(engine.state.value.busy)
    }

    @Test
    fun streamThatEndsWithoutAnEventBecomesAFailedTurn() {
        provider.script(started(), delta("cut off"))
        say("hello")
        assertEquals(TurnStatus.Failed, lastTurn().status)
        assertTrue(conv().api.isEmpty())
    }

    @Test
    fun maxTokensWithBrokenToolInputIsNotCommitted() {
        provider.script(
            started(),
            completed(
                msg(
                    listOf(text("Let me"), toolUse("t1", "set_alarm", "{}")),
                    stop = "max_tokens",
                    broken = setOf("t1"),
                ),
            ),
        )
        say("hello")
        val c = conv()
        assertEquals(TurnStatus.CutShort, c.turns.single().status)
        assertEquals(AiError.CutShort, c.turns.single().error)
        assertTrue(c.api.isEmpty())
        assertTrue(c.pendingToolResults.isEmpty())
        assertTrue(c.turns.single().plan.isEmpty())
    }

    @Test
    fun maxTokensWithCleanToolInputsIsNotCommittedEither() {
        // F9: a cut-off turn is never stored (a thinking block can lack its signature) and never runs tools.
        provider.script(
            started(),
            completed(msg(listOf(text("Partial"), toolUse("t1", "open_app", openWhatsApp)), stop = "max_tokens")),
        )
        say("hello")
        val c = conv()
        val turn = c.turns.single()
        assertEquals(TurnStatus.CutShort, turn.status)
        assertEquals("Partial", turn.answer)
        assertTrue(c.api.isEmpty())
        assertTrue(c.pendingToolResults.isEmpty())
        assertTrue(turn.plan.isEmpty())
        assertEquals(PlanPhase.None, turn.planPhase)
        assertTrue(executor.calls.isEmpty())

        // Retry works for a cut-short turn: it is removed from the display and sent again.
        answer("short this time")
        engine.retry(turn.id)
        assertEquals(listOf(TurnStatus.Done), conv().turns.map { it.status })
        assertEquals(listOf("user", "assistant"), conv().api.map(::role))
    }

    @Test
    fun otherStopReasonsAreAGenericErrorAndNotStored() {
        for ((reason, expected) in listOf(
            "pause_turn" to AiError.ProviderDown,
            "model_context_window_exceeded" to AiError.BadRequest("context_window"),
            null to AiError.ProviderDown,
        )) {
            provider.script(started(), completed(msg(listOf(text("something")), stop = reason)))
            nowMs += minute
            say("hello")
            assertEquals(TurnStatus.Failed, lastTurn().status)
            assertEquals(expected, lastTurn().error)
            assertTrue(conv().api.isEmpty())
        }
    }

    @Test
    fun anEmptyAssistantMessageIsNotStored() {
        provider.script(started(), completed(msg(emptyList())))
        say("hello")
        assertEquals(TurnStatus.Failed, lastTurn().status)
        assertTrue(conv().api.isEmpty())
    }

    // ---------- plans ----------

    @Test
    fun toolUseCreatesProposedPlan() {
        val turn = proposePlan()
        assertEquals(TurnStatus.Done, turn.status)
        assertEquals("On it", turn.answer)
        assertEquals(PlanPhase.Proposed, turn.planPhase)
        assertEquals(listOf("t1", "t2", "t3"), turn.plan.map { it.step.toolUseId })
        assertTrue(turn.plan.all { it.checked && it.outcome == null })
        assertEquals(PlanStep.Alarm("t2", 7, 0, "gym"), turn.plan[1].step)
        // Proposing runs nothing.
        assertTrue(executor.calls.isEmpty())
        assertEquals(listOf("text", "tool_use", "tool_use", "tool_use"), content(conv().api[1]).map(::type))
    }

    @Test
    fun nextUserMessageStartsWithToolResults() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        answer("all set")
        nowMs += minute
        say("thanks")

        val blocks = content(lastRequestMessages().last())
        assertEquals(listOf("tool_result", "tool_result", "tool_result", "text", "text"), blocks.map(::type))
        assertEquals(listOf("t1", "t2", "t3"), blocks.take(3).map { it["tool_use_id"]!!.jsonPrimitive.content })
        assertEquals(contextLine(nowMs, cairo), blocks[3]["text"]!!.jsonPrimitive.content)
        assertEquals("thanks", blocks[4]["text"]!!.jsonPrimitive.content)
        // The results were just sent and committed, so none stay pending.
        assertTrue(conv().pendingToolResults.isEmpty())
        assertEquals(listOf("user", "assistant", "user", "assistant"), conv().api.map(::role))
    }

    @Test
    fun unconfirmedPlanGetsNotRunResultsOnNextSend() {
        val turn = proposePlan()
        val rows = turn.plan
        answer("fine")
        nowMs += minute
        say("never mind, what's the weather")

        val blocks = content(lastRequestMessages().last())
        assertEquals(rows.map { toolResult(it, PlanPhase.NotRun) }, blocks.take(3))
        assertEquals(PlanPhase.NotRun, conv().turns.first().planPhase)
        assertTrue(executor.calls.isEmpty())
        assertTrue(conv().pendingToolResults.isEmpty())
    }

    @Test
    fun notRunResultsSurviveAFailedSend() {
        val turn = proposePlan()
        provider.script(failed(AiError.Offline))
        nowMs += minute
        say("second try")
        // The failed message was never committed, so the results are still waiting.
        assertEquals(turn.plan.map { toolResult(it, PlanPhase.NotRun) }, conv().pendingToolResults)

        answer("ok")
        nowMs += minute
        say("third try")
        val blocks = content(lastRequestMessages().last())
        assertEquals(listOf("tool_result", "tool_result", "tool_result", "text", "text"), blocks.map(::type))
        assertTrue(conv().pendingToolResults.isEmpty())
    }

    @Test
    fun confirmRunsSilentFirstThenOpensFirstUiStep() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)

        assertEquals(listOf("runSilent:t2", "open:t1"), executor.calls)
        val done = lastTurn()
        assertEquals(PlanPhase.Ran, done.planPhase)
        assertEquals(
            listOf(StepOutcome.Opened, StepOutcome.Done, StepOutcome.NotOpenedYet),
            done.plan.map { it.outcome },
        )
        assertEquals(done.plan.map { toolResult(it, PlanPhase.Ran) }, conv().pendingToolResults)
        // An alarm is only "sent to Clock", never "Done".
        val alarmResult = conv().pendingToolResults[1]["content"]!!.jsonPrimitive.content
        assertTrue(alarmResult.startsWith("Sent to the Clock app"))
        assertNotEquals("Done.", alarmResult)
    }

    @Test
    fun uncheckedAndUnresolvedStepsNeverRun() {
        provider.script(
            started(),
            completed(
                msg(
                    listOf(
                        toolUse("t1", "set_alarm", alarm),
                        toolUse("t2", "open_app", """{"app_name":"No Such App"}"""),
                        toolUse("t3", "open_app", openMaps),
                        toolUse("t4", "open_app", openWhatsApp),
                    ),
                    stop = "tool_use",
                ),
            ),
        )
        val turn = say("do things")
        assertEquals(listOf(true, false, true, true), turn.plan.map { it.checked })

        engine.setChecked(turn.id, "t3", false)
        engine.setChecked(turn.id, "t2", true) // an unresolved step can never be ticked
        assertEquals(listOf(true, false, false, true), lastTurn().plan.map { it.checked })

        engine.confirmPlan(turn.id)
        assertEquals(listOf("runSilent:t1", "open:t4"), executor.calls)
        assertEquals(
            listOf(StepOutcome.Done, StepOutcome.Skipped, StepOutcome.Skipped, StepOutcome.Opened),
            lastTurn().plan.map { it.outcome },
        )
        // The unresolved step still answers its tool_use, with an error.
        assertEquals("true", conv().pendingToolResults[1]["is_error"]?.jsonPrimitive?.content)
    }

    @Test
    fun callStepIsDialIntentAndOpensThroughTheExecutor() {
        provider.script(started(), completed(msg(listOf(toolUse("t1", "call_contact", """{"contact_name":"Sara"}""")), stop = "tool_use")))
        val turn = say("call Sara")
        val step = turn.plan.single().step as PlanStep.Call
        assertEquals(CallIntent.Dial, step.intent)
        assertEquals("+201001234567", step.number)

        engine.confirmPlan(turn.id)
        assertEquals(listOf<PlanStep>(step), executor.opened)
        assertEquals(StepOutcome.Opened, lastTurn().plan.single().outcome)
    }

    @Test
    fun failedExecutorOutcomeIsRecordedAsAnError() {
        executor.openOutcome = StepOutcome.Failed
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        assertEquals(StepOutcome.Failed, lastTurn().plan[0].outcome)
        assertEquals("true", conv().pendingToolResults[0]["is_error"]?.jsonPrimitive?.content)
    }

    @Test
    fun confirmRunsOnlyOnceAndOnlyOnTheLastProposedTurn() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        engine.confirmPlan(turn.id)
        engine.cancelPlan(turn.id)
        assertEquals(listOf("runSilent:t2", "open:t1"), executor.calls)
        assertEquals(PlanPhase.Ran, lastTurn().planPhase)

        engine.confirmPlan("no-such-turn")
        assertEquals(2, executor.calls.size)
    }

    @Test
    fun secondWriteFailingLeavesThePlanRanAndNotRerunnable() {
        val turn = proposePlan()
        fakeStore.failNthWriteFromNow(2)
        engine.confirmPlan(turn.id)
        assertEquals(listOf("runSilent:t2", "open:t1"), executor.calls)
        val stored = lastTurn()
        assertEquals(PlanPhase.Ran, stored.planPhase)
        assertEquals(StepOutcome.Failed, stored.plan[0].outcome)

        engine.confirmPlan(turn.id)
        assertEquals(2, executor.calls.size)
    }

    @Test
    fun firstWriteFailingNeverCallsTheExecutor() {
        val turn = proposePlan()
        fakeStore.failNthWriteFromNow(1)
        engine.confirmPlan(turn.id)
        assertTrue(executor.calls.isEmpty())
    }

    @Test
    fun openStepIsMarkedBeforeOpeningAndASecondTapDoesNothing() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        fakeStore.failNthWriteFromNow(2)
        engine.openStep(turn.id, "t3")
        assertEquals(StepOutcome.Failed, lastTurn().plan[2].outcome)
        engine.openStep(turn.id, "t3")
        assertEquals(listOf("runSilent:t2", "open:t1", "open:t3"), executor.calls)
    }

    @Test
    fun openStepNeverOpensWhenTheFirstWriteFails() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        fakeStore.failNthWriteFromNow(1)
        engine.openStep(turn.id, "t3")
        assertEquals(listOf("runSilent:t2", "open:t1"), executor.calls)
    }

    @Test
    fun confirmIgnoresAPlanThatAnotherTurnSuperseded() {
        val first = proposePlan()
        answer("fine")
        nowMs += minute
        say("never mind")
        engine.confirmPlan(first.id)
        assertTrue(executor.calls.isEmpty())
        assertEquals(PlanPhase.NotRun, conv().turns.first().planPhase)
    }

    @Test
    fun openStepUpdatesPendingResult() {
        val turn = proposePlan()
        engine.confirmPlan(turn.id)
        val before = conv().pendingToolResults
        assertEquals(toolResult(lastTurn().plan[2], PlanPhase.Ran), before[2])
        assertTrue(before[2]["content"]!!.jsonPrimitive.content.contains("not opened yet"))

        engine.openStep(turn.id, "t3")

        assertEquals(listOf("runSilent:t2", "open:t1", "open:t3"), executor.calls)
        assertEquals(StepOutcome.Opened, lastTurn().plan[2].outcome)
        val after = conv().pendingToolResults
        assertEquals(toolResult(lastTurn().plan[2], PlanPhase.Ran), after[2])
        assertNotEquals(before[2], after[2])
        assertEquals(before[0], after[0])
        assertEquals(before[1], after[1])

        // Only a step that is waiting to be opened can be opened.
        engine.openStep(turn.id, "t3")
        engine.openStep(turn.id, "t1")
        assertEquals(3, executor.calls.size)
    }

    @Test
    fun cancelPlanSkipsAll() {
        val turn = proposePlan()
        engine.cancelPlan(turn.id)
        val done = lastTurn()
        assertEquals(PlanPhase.Cancelled, done.planPhase)
        assertTrue(done.plan.all { it.outcome == StepOutcome.Skipped })
        assertEquals(done.plan.map { toolResult(it, PlanPhase.Cancelled) }, conv().pendingToolResults)
        assertTrue(executor.calls.isEmpty())

        // They still answer the tool_uses on the next send.
        answer("ok")
        nowMs += minute
        say("hello")
        assertEquals(
            listOf("tool_result", "tool_result", "tool_result", "text", "text"),
            content(lastRequestMessages().last()).map(::type),
        )
    }

    // ---------- conversations and storage ----------

    @Test
    fun withinThirtyMinutesTheConversationIsReused() {
        answer("one")
        say("first")
        nowMs += 30 * minute
        answer("two")
        say("second")
        assertEquals(1, data().conversations.size)
        assertEquals(2, conv().turns.size)
    }

    @Test
    fun rolloverAfter30MinutesStartsNewConversation() {
        answer("one")
        say("first")
        val firstId = conv().id
        nowMs += 30 * minute + 1
        answer("two")
        say("second")

        val conversations = data().conversations
        assertEquals(2, conversations.size)
        assertEquals(firstId, conversations[0].id)
        assertNotEquals(firstId, conversations[1].id)
        // The new conversation starts with an empty history.
        assertEquals(listOf("user"), provider.requests[1].messages.map(::role))
        assertEquals(1, conversations[1].turns.size)
        assertEquals(nowMs, conversations[1].startedAtMillis)
    }

    @Test
    fun promptVersionChangeStartsNewConversation() {
        runBlocking {
            chatStore.update {
                it.copy(
                    conversations = listOf(
                        Conversation(
                            "old",
                            promptVersion = ToolCatalog.PROMPT_VERSION - 1,
                            startedAtMillis = fixedNow,
                            lastAtMillis = fixedNow,
                            turns = listOf(ChatTurn("t-old", fixedNow, "earlier", false, "ok", TurnStatus.Done)),
                        ),
                    ),
                )
            }
        }
        answer("hi")
        say("hello")
        val conversations = data().conversations
        assertEquals(2, conversations.size)
        assertEquals("old", conversations[0].id)
        assertEquals(ToolCatalog.PROMPT_VERSION, conversations[1].promptVersion)
        assertEquals(1, conversations[1].turns.size)
    }

    @Test
    fun keepsAtMost20EarlierConversations() {
        repeat(25) { i ->
            answer("a$i")
            say("m$i")
            nowMs += 31 * minute
        }
        val conversations = data().conversations
        assertEquals(21, conversations.size)
        assertEquals("m4", conversations.first().turns.single().userText)
        assertEquals("m24", conversations.last().turns.single().userText)
    }

    @Test
    fun usageRecordedPerMonthAndModel() {
        provider.script(started(), completed(msg(listOf(text("one")), usage = Usage(100, 10))))
        say("december")

        nowMs = ZonedDateTime.of(2027, 1, 10, 9, 0, 0, 0, cairo).toInstant().toEpochMilli()
        provider.script(
            started("claude-sonnet-5-5"),
            completed(
                msg(
                    listOf(text("two")),
                    model = "claude-sonnet-5-5",
                    usage = Usage(70, 7),
                    perModel = listOf(
                        ModelUsage(opus, Usage(50, 5)),
                        ModelUsage("claude-sonnet-5-5", Usage(20, 2)),
                    ),
                ),
            ),
        )
        say("january")

        assertEquals(
            listOf(
                UsageRow("2026-12", opus, Usage(100, 10)),
                UsageRow("2027-01", opus, Usage(50, 5)),
                UsageRow("2027-01", "claude-sonnet-5-5", Usage(20, 2)),
            ),
            data().usage,
        )
    }

    @Test
    fun usageMonthFollowsTheOwnersZone() {
        nowMs = ZonedDateTime.of(2026, 12, 31, 23, 30, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        provider.script(started(), completed(msg(listOf(text("late")), usage = Usage(1, 1))))
        say("new year in Cairo")
        assertEquals("2027-01", data().usage.single().month)
    }

    @Test
    fun usageIsRecordedPerAnsweringModelOnAFallback() {
        provider.script(
            started(opus),
            completed(
                msg(
                    listOf(text("answered by the fallback")),
                    model = "claude-sonnet-5-5",
                    usage = Usage(60, 6),
                    perModel = listOf(ModelUsage(opus, Usage(40, 1)), ModelUsage("claude-sonnet-5-5", Usage(20, 5))),
                ),
            ),
        )
        say("hello")
        assertEquals(
            listOf(UsageRow("2026-12", opus, Usage(40, 1)), UsageRow("2026-12", "claude-sonnet-5-5", Usage(20, 5))),
            data().usage,
        )
    }

    @Test
    fun clearHistoryKeepsUsage() = runBlocking {
        answer("one")
        say("first")
        assertTrue(data().usage.isNotEmpty())
        val usage = data().usage

        engine.clearHistory()

        assertTrue(data().conversations.isEmpty())
        assertEquals(usage, data().usage)
    }

    @Test
    fun clearHistoryStopsAnInFlightTurnFirst() = runBlocking {
        val gate = Step.Gate()
        provider.script(started(opus, Usage(6, 0)), delta("x"), gate)
        engine.send("first", viaVoice = false)
        engine.clearHistory()
        assertTrue(data().conversations.isEmpty())
        assertEquals(listOf(UsageRow("2026-12", opus, Usage(6, 0))), data().usage)
        assertFalse(engine.state.value.busy)
    }

    @Test
    fun newChatStartsAnEmptyConversationUnlessTheCurrentOneIsEmpty() {
        engine.newChat()
        assertTrue(data().conversations.isEmpty())

        answer("one")
        say("first")
        val oldId = conv().id
        engine.newChat()
        assertEquals(2, data().conversations.size)
        assertTrue(conv().turns.isEmpty())
        assertNotEquals(oldId, conv().id)

        // A second newChat on the empty one changes nothing.
        engine.newChat()
        assertEquals(2, data().conversations.size)

        // The next send goes into the new conversation with a fresh history.
        answer("two")
        say("second")
        assertEquals(listOf("user"), lastRequestMessages().map(::role))
    }

    @Test
    fun newChatExpiresAProposedPlan() {
        proposePlan()
        engine.newChat()
        val old = data().conversations.first()
        assertEquals(PlanPhase.NotRun, old.turns.single().planPhase)
        assertEquals(
            old.turns.single().plan.map { toolResult(it, PlanPhase.NotRun) },
            old.pendingToolResults,
        )
    }

    @Test
    fun retryResendsAFailedTurnInPlace() {
        provider.script(failed(AiError.Offline))
        val failedTurn = say("hello again")
        assertEquals(TurnStatus.Failed, failedTurn.status)

        answer("there you are")
        engine.retry(failedTurn.id)

        val turns = conv().turns
        assertEquals(1, turns.size)
        assertNotEquals(failedTurn.id, turns.single().id)
        assertEquals("hello again", turns.single().userText)
        assertEquals(TurnStatus.Done, turns.single().status)
        assertEquals(2, provider.requests.size)
        assertEquals(listOf("user", "assistant"), conv().api.map(::role))
    }

    @Test
    fun retryKeepsTheVoiceFlagAndIgnoresDoneTurns() {
        provider.script(failed(AiError.Offline))
        assertTrue(engine.send("spoken words", viaVoice = true))
        val failedTurn = lastTurn()
        answer("heard you")
        engine.retry(failedTurn.id)
        assertTrue(lastTurn().viaVoice)

        val doneId = lastTurn().id
        engine.retry(doneId)
        assertEquals(2, provider.requests.size)
        assertEquals(listOf(doneId), conv().turns.map { it.id })
    }

    @Test
    fun retryWithoutAKeyChangesNothing() {
        provider.script(failed(AiError.Offline))
        val failedTurn = say("hello")
        keys.remove()
        engine.retry(failedTurn.id)
        assertEquals(listOf(failedTurn.id), conv().turns.map { it.id })
        assertEquals(1, provider.requests.size)
    }

    @Test
    fun turnsSurviveARealFileStore() {
        val dir = File.createTempFile("agentdroid-engine", "").also { it.delete(); it.mkdirs() }
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob().also { scopes += it })
        try {
            val store = ChatStore.forFile(File(dir, "chat.json"), scope)
            engine = newEngine(store)
            chatStore = store
            answer("persisted")
            runBlocking {
                withTimeout(10_000) {
                    engine.send("hello file", viaVoice = false)
                    store.data.first { d -> d.conversations.lastOrNull()?.turns?.lastOrNull()?.status == TurnStatus.Done }
                }
            }
            assertEquals(listOf("user", "assistant"), conv().api.map(::role))
        } finally {
            runBlocking { scopes.forEach { it.cancelAndJoin() } }
            dir.deleteRecursively()
        }
    }
}
