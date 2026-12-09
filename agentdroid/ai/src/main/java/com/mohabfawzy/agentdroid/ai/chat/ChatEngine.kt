package com.mohabfawzy.agentdroid.ai.chat

import com.mohabfawzy.agentdroid.ai.api.EchoRule
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AssembledMessage
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.ChatState
import com.mohabfawzy.agentdroid.ai.model.ChatTurn
import com.mohabfawzy.agentdroid.ai.model.Conversation
import com.mohabfawzy.agentdroid.ai.model.PlanExecutor
import com.mohabfawzy.agentdroid.ai.model.PlanPhase
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.model.TurnStatus
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.ai.model.isSilent
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.store.ChatStore
import com.mohabfawzy.agentdroid.ai.store.KeyRead
import com.mohabfawzy.agentdroid.ai.tools.PlanBuilder
import com.mohabfawzy.agentdroid.ai.tools.ToolCatalog
import com.mohabfawzy.agentdroid.ai.tools.toolResult
import com.mohabfawzy.agentdroid.data.AiSettings
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Drives one conversation with Claude: sends, streams, commits, proposes plans and runs them.
 *
 * History rules (all of them keep the API log valid and append-only):
 * - A turn is committed (the user message and Claude's answer appended to [Conversation.api]) only when
 *   the stream ends in `end_turn`, `tool_use` or `stop_sequence`. A refusal, a cut-short answer, any other
 *   stop reason, a failure and a cancel are shown but never stored, and they never run a tool.
 * - Every `tool_use` that is stored gets a `tool_result` at the start of the next user message. The plan
 *   rows come from the tool calls that survive [EchoRule.forHistory], so a result never names a call that
 *   history no longer holds.
 * - A plan runs only on [confirmPlan], called by the owner. Nothing else in here runs a step.
 *
 * All store writes go through [mutex]. Calling [send] reads the key store: call it off the main thread
 * if the Keystore is slow on the device.
 */
class ChatEngine(
    private val provider: AiProvider,
    private val store: ChatStore,
    private val keys: ApiKeyStore,
    private val settings: Flow<AiSettings>,
    private val planner: PlanBuilder,
    private val executor: PlanExecutor,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val zone: () -> ZoneId,
    private val newId: () -> String,
) {
    /** The streamed text of the turn in flight. Kept in memory only: the store is written when the turn ends. */
    private data class Inflight(val turnId: String, val answer: String)

    private class Prepared(val conversationId: String, val userMsg: JsonObject, val request: ChatRequest)

    private val mutex = Mutex()
    private val inflight = MutableStateFlow<Inflight?>(null)
    private val jobLock = Any()
    private var turnJob: Job? = null

    val state: StateFlow<ChatState> = combine(store.data, keys.hasKey, inflight) { data, hasKey, flight ->
        ChatState(
            loaded = true,
            hasKey = hasKey,
            conversations = if (flight == null) data.conversations else data.conversations.map { it.showing(flight) },
            busy = flight != null,
        )
    }.stateIn(scope, SharingStarted.Eagerly, ChatState(hasKey = keys.hasKey.value))

    /**
     * Returns false, and does nothing, when [text] is blank or no key is stored. A key that exists but
     * cannot be read right now ([KeyRead.Locked]) still starts a turn: it ends at once as a retryable
     * "locked" error, the key is kept and the provider is not called.
     */
    fun send(text: String, viaVoice: Boolean): Boolean = start(text, viaVoice, replacing = null)

    /** Stops the turn in flight, if any: it is marked Stopped and nothing is committed. */
    fun cancel() {
        synchronized(jobLock) { turnJob?.cancel() }
    }

    /** Sends a Failed, Stopped or CutShort turn's text again; the old turn leaves the display. */
    fun retry(turnId: String) {
        val turn = state.value.conversations.lastOrNull()?.turns?.firstOrNull { it.id == turnId } ?: return
        if (turn.status !in RETRYABLE) return
        start(turn.userText, turn.viaVoice, replacing = turnId)
    }

    /** Starts a new empty conversation, unless the current one has no turns. */
    fun newChat() {
        synchronized(jobLock) {
            val previous = turnJob
            previous?.cancel()
            turnJob = scope.launch {
                // Shielded: a send that follows must not cancel the new conversation before it exists.
                withContext(NonCancellable) {
                    previous?.join()
                    mutex.withLock { startNewConversation() }
                }
            }
        }
    }

    fun setChecked(turnId: String, toolUseId: String, checked: Boolean) {
        scope.launch { mutex.withLock { applyChecked(turnId, toolUseId, checked) } }
    }

    /** The owner's explicit go-ahead. Nothing else runs a plan. */
    fun confirmPlan(turnId: String) {
        scope.launch { mutex.withLock { runPlan(turnId) } }
    }

    fun cancelPlan(turnId: String) {
        scope.launch { mutex.withLock { dropPlan(turnId) } }
    }

    /** Opens a step that [confirmPlan] left as NotOpenedYet. */
    fun openStep(turnId: String, toolUseId: String) {
        scope.launch { mutex.withLock { openLaterStep(turnId, toolUseId) } }
    }

    /** Drops every conversation and keeps the usage ledger. A turn in flight is stopped first. */
    suspend fun clearHistory() {
        val running = synchronized(jobLock) { turnJob }
        running?.cancelAndJoin()
        mutex.withLock { store.clearConversations() }
    }

    // ---------- send ----------

    private fun start(text: String, viaVoice: Boolean, replacing: String?): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val locked = when (keys.read()) {
            KeyRead.None -> return false
            KeyRead.Locked -> true
            is KeyRead.Found -> false
        }
        synchronized(jobLock) {
            val previous = turnJob
            previous?.cancel()
            val turnId = newId()
            inflight.value = Inflight(turnId, "")
            turnJob = scope.launch { runTurn(previous, turnId, clean, viaVoice, replacing, locked) }
        }
        return true
    }

    private suspend fun runTurn(
        previous: Job?,
        turnId: String,
        text: String,
        viaVoice: Boolean,
        replacing: String?,
        locked: Boolean,
    ) {
        var prepared: Prepared? = null
        var terminal = false
        var startedModel: String? = null
        var startedUsage: Usage? = null
        try {
            // Shielded: the turn is either created whole or not at all.
            withContext(NonCancellable) {
                previous?.join()
                prepared = prepare(turnId, text, viaVoice, replacing, locked)
            }
            val p = prepared
            if (p == null) {
                terminal = true
                return
            }
            provider.stream(p.request).collect { event ->
                if (terminal) return@collect
                when (event) {
                    is AiEvent.Started -> {
                        startedModel = event.model
                        startedUsage = event.usage
                    }
                    is AiEvent.TextDelta ->
                        inflight.update { f -> if (f?.turnId == turnId) f.copy(answer = f.answer + event.text) else f }
                    is AiEvent.Completed -> {
                        terminal = true
                        withContext(NonCancellable) { complete(p, turnId, event.message) }
                    }
                    is AiEvent.Failed -> {
                        terminal = true
                        withContext(NonCancellable) {
                            event.usage?.let { addUsage(startedModel ?: p.request.model, it) }
                            markStreaming(p, turnId, TurnStatus.Failed, event.error, partial(turnId))
                        }
                    }
                }
            }
            if (!terminal) {
                terminal = true
                withContext(NonCancellable) { markStreaming(p, turnId, TurnStatus.Failed, AiError.ProviderDown, partial(turnId)) }
            }
        } catch (e: CancellationException) {
            val p = prepared
            if (p != null && !terminal) {
                withContext(NonCancellable) {
                    startedUsage?.let { addUsage(startedModel ?: p.request.model, it) }
                    markStreaming(p, turnId, TurnStatus.Stopped, null, partial(turnId))
                }
            }
            throw e
        } catch (e: Exception) {
            // The provider broke its contract (it should never throw), or a store write failed. Only the
            // type is of interest: nothing from the exception is kept.
            val p = prepared
            if (p != null) {
                withContext(NonCancellable) { markStreaming(p, turnId, TurnStatus.Failed, AiError.ProviderDown, partial(turnId)) }
            }
        } finally {
            inflight.update { if (it?.turnId == turnId) null else it }
        }
    }

    /**
     * Picks the conversation, expires an unanswered plan into NotRun results, and stores the new turn
     * (Streaming, or Failed when the key is locked). Returns null when no request should be made.
     */
    private suspend fun prepare(turnId: String, text: String, viaVoice: Boolean, replacing: String?, locked: Boolean): Prepared? {
        val model = settings.first().model
        var prepared: Prepared? = null
        mutex.withLock {
            val at = now()
            store.update { data ->
                var conversations = data.conversations
                if (replacing != null) conversations = conversations.withoutRetryable(replacing)
                val current = conversations.lastOrNull()
                val reuse = current != null &&
                    at - current.lastAtMillis <= ROLLOVER_MILLIS &&
                    current.promptVersion == ToolCatalog.PROMPT_VERSION
                if (!reuse) {
                    if (current != null) {
                        // An empty conversation is not worth keeping; any other one is closed.
                        conversations = conversations.dropLast(1) + if (current.turns.isEmpty()) emptyList() else listOf(current.expireProposed())
                    }
                    conversations = (conversations + Conversation(newId(), ToolCatalog.PROMPT_VERSION, at, at)).takeLast(MAX_CONVERSATIONS)
                }
                val conversation = conversations.last().expireProposed()
                val userMsg = userMessage(conversation.pendingToolResults, text, at)
                val turn = ChatTurn(
                    id = turnId,
                    atMillis = at,
                    userText = text,
                    viaVoice = viaVoice,
                    status = if (locked) TurnStatus.Failed else TurnStatus.Streaming,
                    error = if (locked) AiError.KeyLocked else null,
                )
                if (!locked) {
                    prepared = Prepared(
                        conversation.id,
                        userMsg,
                        ChatRequest(model, ToolCatalog.systemPrompt, ToolCatalog.tools, conversation.api + userMsg),
                    )
                }
                data.copy(conversations = conversations.dropLast(1) + conversation.copy(turns = conversation.turns + turn))
            }
        }
        return prepared
    }

    private fun userMessage(pendingResults: List<JsonObject>, text: String, at: Long): JsonObject = buildJsonObject {
        put("role", "user")
        put(
            "content",
            buildJsonArray {
                pendingResults.forEach { add(it) }
                add(textBlock(contextLine(at, zone())))
                add(textBlock(text))
            },
        )
    }

    private fun textBlock(text: String) = buildJsonObject {
        put("type", "text")
        put("text", text)
    }

    // ---------- the end of a turn ----------

    private suspend fun complete(p: Prepared, turnId: String, msg: AssembledMessage) {
        // Every attempt is billed to the model that ran it, so a fallback turn has one row per model.
        val month = month()
        mutex.withLock { msg.usageByModel.forEach { store.addUsage(month, it.model, it.usage) } }

        when (msg.stopReason) {
            "refusal" -> markStreaming(p, turnId, TurnStatus.Refused, AiError.Refused, answer = "")
            "max_tokens" -> markStreaming(p, turnId, TurnStatus.CutShort, AiError.CutShort, answer = msg.text)
            "end_turn", "tool_use", "stop_sequence" -> commit(p, turnId, msg)
            "model_context_window_exceeded" ->
                markStreaming(p, turnId, TurnStatus.Failed, AiError.BadRequest("context_window"), partial(turnId))
            else -> {
                // pause_turn, or a reason this build does not know (or none): a generic error, never stored.
                markStreaming(p, turnId, TurnStatus.Failed, AiError.ProviderDown, partial(turnId))
            }
        }
    }

    private suspend fun commit(p: Prepared, turnId: String, msg: AssembledMessage) {
        val echoed = EchoRule.forHistory(msg.content)
        if (echoed.isEmpty()) {
            markStreaming(p, turnId, TurnStatus.Failed, AiError.ProviderDown, partial(turnId))
            return
        }
        // Rows only for the tool calls history keeps: the next request answers exactly those.
        val kept = echoed.filter { it.string("type") == "tool_use" }.mapNotNull { it.string("id") }.toSet()
        val uses = msg.toolUses.filter { it.id in kept }
        val rows = if (uses.isEmpty()) emptyList() else planner.build(uses)
        val assistant = buildJsonObject {
            put("role", "assistant")
            put("content", JsonArray(echoed))
        }
        val at = now()
        mutex.withLock {
            store.update { data ->
                data.updateConversation(p.conversationId) { c ->
                    c.copy(
                        api = c.api + p.userMsg + assistant,
                        // The results pending when the request was built were just sent.
                        pendingToolResults = emptyList(),
                        lastAtMillis = at,
                        turns = c.turns.map {
                            if (it.id != turnId) it else it.copy(
                                status = TurnStatus.Done,
                                answer = msg.text,
                                error = null,
                                plan = rows,
                                planPhase = if (rows.isEmpty()) PlanPhase.None else PlanPhase.Proposed,
                            )
                        },
                    )
                }
            }
        }
    }

    /** Ends a turn that is still Streaming. A turn that already ended (committed, say) is left alone. */
    private suspend fun markStreaming(p: Prepared, turnId: String, status: TurnStatus, error: AiError?, answer: String) {
        mutex.withLock {
            store.update { data ->
                data.updateConversation(p.conversationId) { c ->
                    c.copy(
                        turns = c.turns.map {
                            if (it.id == turnId && it.status == TurnStatus.Streaming) it.copy(status = status, error = error, answer = answer) else it
                        },
                    )
                }
            }
        }
    }

    private fun partial(turnId: String): String = inflight.value?.takeIf { it.turnId == turnId }?.answer.orEmpty()

    private suspend fun addUsage(model: String, usage: Usage) {
        val month = month()
        mutex.withLock { store.addUsage(month, model, usage) }
    }

    private fun month(): String = YearMonth.from(Instant.ofEpochMilli(now()).atZone(zone())).toString()

    // ---------- plans (every function here runs under [mutex]) ----------

    private suspend fun runPlan(turnId: String) {
        val conversation = store.data.first().conversations.lastOrNull() ?: return
        val turn = conversation.turns.lastOrNull()?.takeIf { it.id == turnId && it.planPhase == PlanPhase.Proposed } ?: return

        // Mark the plan Ran BEFORE anything fires. Rows about to run read Failed until the real outcome
        // lands, so a crash or a failed second write can never leave a card that looks unrun.
        val provisional = turn.plan.map {
            it.copy(outcome = if (!it.checked || it.step is PlanStep.Unresolved) StepOutcome.Skipped else StepOutcome.Failed)
        }
        if (!persistRan(conversation.id, turnId, provisional)) return

        // Unticked and unresolved steps never run.
        val outcomes = arrayOfNulls<StepOutcome>(turn.plan.size)
        turn.plan.forEachIndexed { i, row ->
            if (!row.checked || row.step is PlanStep.Unresolved) outcomes[i] = StepOutcome.Skipped
        }
        // Alarms and timers first: they need no screen.
        turn.plan.forEachIndexed { i, row ->
            if (outcomes[i] == null && row.step.isSilent) outcomes[i] = attempt { executor.runSilent(row.step) }
        }
        // Android lets one app come to the front at a time: the first one opens, the rest wait for a tap.
        var opened = false
        turn.plan.forEachIndexed { i, row ->
            if (outcomes[i] == null) {
                outcomes[i] = if (!opened) {
                    opened = true
                    attempt { executor.open(row.step) }
                } else {
                    StepOutcome.NotOpenedYet
                }
            }
        }
        val rows = turn.plan.mapIndexed { i, row -> row.copy(outcome = outcomes[i]) }
        persistRan(conversation.id, turnId, rows)
    }

    /** Writes [rows] with the plan marked Ran; false when the write failed, so the caller can stop. */
    private suspend fun persistRan(conversationId: String, turnId: String, rows: List<PlanRow>): Boolean =
        try {
            store.update { data ->
                data.updateConversation(conversationId) { c ->
                    c.copy(
                        turns = c.turns.map { if (it.id == turnId) it.copy(plan = rows, planPhase = PlanPhase.Ran) else it },
                        pendingToolResults = rows.map { toolResult(it, PlanPhase.Ran) },
                    )
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }

    private suspend fun dropPlan(turnId: String) {
        store.update { data ->
            val conversation = data.conversations.lastOrNull() ?: return@update data
            val turn = conversation.turns.lastOrNull()?.takeIf { it.id == turnId && it.planPhase == PlanPhase.Proposed }
                ?: return@update data
            val rows = turn.plan.map { it.copy(outcome = StepOutcome.Skipped) }
            data.updateConversation(conversation.id) { c ->
                c.copy(
                    turns = c.turns.map { if (it.id == turnId) it.copy(plan = rows, planPhase = PlanPhase.Cancelled) else it },
                    pendingToolResults = rows.map { toolResult(it, PlanPhase.Cancelled) },
                )
            }
        }
    }

    private suspend fun applyChecked(turnId: String, toolUseId: String, checked: Boolean) {
        store.update { data ->
            val conversation = data.conversations.lastOrNull() ?: return@update data
            conversation.turns.lastOrNull()?.takeIf { it.id == turnId && it.planPhase == PlanPhase.Proposed }
                ?: return@update data
            data.updateConversation(conversation.id) { c ->
                c.copy(
                    turns = c.turns.map { turn ->
                        if (turn.id != turnId) turn else turn.copy(
                            plan = turn.plan.map { row ->
                                // An unresolved step can never be ticked.
                                if (row.step.toolUseId == toolUseId && row.step !is PlanStep.Unresolved) row.copy(checked = checked) else row
                            },
                        )
                    },
                )
            }
        }
    }

    private suspend fun openLaterStep(turnId: String, toolUseId: String) {
        val conversation = store.data.first().conversations.firstOrNull { c -> c.turns.any { it.id == turnId } } ?: return
        val turn = conversation.turns.first { it.id == turnId }
        val row = turn.plan.firstOrNull { it.step.toolUseId == toolUseId && it.outcome == StepOutcome.NotOpenedYet } ?: return
        // Mark the step before opening it, so a second tap can never open it twice.
        if (!persistStep(conversation.id, turnId, row.copy(outcome = StepOutcome.Failed))) return
        persistStep(conversation.id, turnId, row.copy(outcome = attempt { executor.open(row.step) }))
    }

    private suspend fun persistStep(conversationId: String, turnId: String, updated: PlanRow): Boolean {
        val toolUseId = updated.step.toolUseId
        return try {
            store.update { data ->
                data.updateConversation(conversationId) { c ->
                    c.copy(
                        turns = c.turns.map { t ->
                            if (t.id != turnId) t else t.copy(plan = t.plan.map { if (it.step.toolUseId == toolUseId) updated else it })
                        },
                        // Only a result that has not been sent yet can still change.
                        pendingToolResults = c.pendingToolResults.map {
                            if (it.string("tool_use_id") == toolUseId) toolResult(updated, PlanPhase.Ran) else it
                        },
                    )
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun startNewConversation() {
        store.update { data ->
            val current = data.conversations.lastOrNull()
            if (current == null || current.turns.isEmpty()) return@update data
            val at = now()
            data.copy(
                conversations = (
                    data.conversations.dropLast(1) + current.expireProposed() +
                        Conversation(newId(), ToolCatalog.PROMPT_VERSION, at, at)
                    ).takeLast(MAX_CONVERSATIONS),
            )
        }
    }

    /** The executor should return an outcome, never throw; if it does, the step failed. */
    private suspend fun attempt(run: suspend () -> StepOutcome): StepOutcome =
        try {
            run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StepOutcome.Failed
        }

    // ---------- pure helpers ----------

    private fun Conversation.showing(flight: Inflight): Conversation =
        copy(turns = turns.map { if (it.id == flight.turnId && it.status == TurnStatus.Streaming) it.copy(answer = flight.answer) else it })

    /** An unanswered plan can no longer run: it becomes NotRun and its results wait for the next message. */
    private fun Conversation.expireProposed(): Conversation {
        val proposed = turns.filter { it.planPhase == PlanPhase.Proposed }
        if (proposed.isEmpty()) return this
        return copy(
            turns = turns.map { if (it.planPhase == PlanPhase.Proposed) it.copy(planPhase = PlanPhase.NotRun) else it },
            pendingToolResults = pendingToolResults + proposed.flatMap { turn -> turn.plan.map { toolResult(it, PlanPhase.NotRun) } },
        )
    }

    private fun List<Conversation>.withoutRetryable(turnId: String): List<Conversation> {
        val current = lastOrNull() ?: return this
        val kept = current.turns.filterNot { it.id == turnId && it.status in RETRYABLE }
        return dropLast(1) + current.copy(turns = kept)
    }

    private fun ChatData.updateConversation(id: String, change: (Conversation) -> Conversation): ChatData =
        copy(conversations = conversations.map { if (it.id == id) change(it) else it })

    private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private companion object {
        const val ROLLOVER_MILLIS = 30 * 60_000L
        const val MAX_CONVERSATIONS = 21
        val RETRYABLE = setOf(TurnStatus.Failed, TurnStatus.Stopped, TurnStatus.CutShort)
    }
}
