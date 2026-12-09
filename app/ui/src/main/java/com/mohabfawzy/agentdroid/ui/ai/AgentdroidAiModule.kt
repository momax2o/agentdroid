package com.mohabfawzy.agentdroid.ui.ai

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import com.mohabfawzy.agentdroid.ai.api.AnthropicClient
import com.mohabfawzy.agentdroid.ai.api.HttpTransport
import com.mohabfawzy.agentdroid.ai.api.KtorHttpTransport
import com.mohabfawzy.agentdroid.ai.chat.ChatEngine
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.messageRes
import com.mohabfawzy.agentdroid.ai.model.PlanExecutor
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.store.ChatStore
import com.mohabfawzy.agentdroid.ai.store.KeyRead
import com.mohabfawzy.agentdroid.ai.tools.PlanBuilder
import com.mohabfawzy.agentdroid.ai.voice.AndroidSpeechInput
import com.mohabfawzy.agentdroid.ai.voice.AnswerSpeaker
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.ui.ai.actions.AndroidAppResolver
import com.mohabfawzy.agentdroid.ui.ai.actions.AndroidContactResolver
import com.mohabfawzy.agentdroid.ui.ai.actions.AndroidPlanExecutor
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Claude's bindings. Every one is a lazy `single`: nothing here is created at launch. The
 * orb's controller is the first to be asked for (when Home draws, and only while Claude is on); it warms the key store
 * on the AI scope, and builds the chat, the speech and the network only when they are used.
 */
val agentdroidAiModule = module {
    single(named("aiScope")) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    single { ApiKeyStore.create(androidContext()) }
    single { ChatStore.create(androidContext(), get(named("aiScope"))) }
    single<HttpTransport> { KtorHttpTransport() }
    single<AiProvider> {
        AnthropicClient(
            get(),
            apiKey = { withContext(Dispatchers.IO) { (get<ApiKeyStore>().read() as? KeyRead.Found)?.key } },
        )
    }

    single<ContactResolver> { AndroidContactResolver(androidContext()) }
    single<AppResolver> { AndroidAppResolver(androidContext()) }
    single<PlanExecutor> { AndroidPlanExecutor(androidContext()) }
    single { PlanBuilder(get(), get(), { get<PlanExecutor>().whatsAppPackage() }, ZoneId::systemDefault) }

    single {
        ChatEngine(
            provider = get(),
            store = get(),
            keys = get(),
            settings = get<AgentdroidPrefs>().ai,
            planner = get(),
            executor = get(),
            scope = get(named("aiScope")),
            now = System::currentTimeMillis,
            zone = ZoneId::systemDefault,
            newId = { UUID.randomUUID().toString() },
        )
    }

    single<SpeechInput> { AndroidSpeechInput(androidContext()) }
    single { AnswerSpeaker(androidContext()) }
    single<ClaudeAppHandoff> { AndroidClaudeAppHandoff(androidContext()) }

    single {
        val context: Context = androidContext()
        val aiScope: CoroutineScope = get(named("aiScope"))
        val prefs: AgentdroidPrefs = get()
        // The key store does Keystore and disk work: open it off the main thread, now. Until
        // it is open a hold assumes a key exists; the chat then shows the real answer.
        val keyStore = AtomicReference<ApiKeyStore?>(null)
        aiScope.launch { keyStore.set(get<ApiKeyStore>()) }
        ClaudeOrbController(
            speech = get(),
            settings = prefs.ai.stateIn(aiScope, SharingStarted.Eagerly, AiSettings()),
            hasKey = { keyStore.get()?.hasKey?.value ?: true },
            openChat = { start -> context.startActivity(ChatActivity.intent(context, start).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            handoff = get(),
            showError = { error -> Toast.makeText(context, error.messageRes().res, Toast.LENGTH_LONG).show() },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            now = SystemClock::elapsedRealtime,
        )
    }

    single { AskClaudeEntry(get(), get()) }
}
