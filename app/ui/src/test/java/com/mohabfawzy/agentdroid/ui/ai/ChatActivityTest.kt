package com.mohabfawzy.agentdroid.ui.ai

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.Lifecycle
import com.mohabfawzy.agentdroid.ai.chat.ChatEngine
import com.mohabfawzy.agentdroid.ai.model.AiEvent
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.AppMatch
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import com.mohabfawzy.agentdroid.ai.model.ChatRequest
import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.PlanExecutor
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.store.ChatStore
import com.mohabfawzy.agentdroid.ai.store.SecretCipher
import com.mohabfawzy.agentdroid.ai.tools.PlanBuilder
import com.mohabfawzy.agentdroid.ai.voice.AnswerSpeaker
import com.mohabfawzy.agentdroid.ai.voice.SpeechAvailability
import com.mohabfawzy.agentdroid.ai.voice.SpeechEvent
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.core.SafeMode
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.SpeechLanguage
import java.io.File
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private class CountingProvider : AiProvider {
    val calls = AtomicInteger()
    override fun stream(request: ChatRequest): Flow<AiEvent> {
        calls.incrementAndGet()
        return emptyFlow()
    }
}

private object IdentityCipher : SecretCipher {
    override fun encrypt(plain: ByteArray) = plain
    override fun decrypt(blob: ByteArray) = blob
    override fun discardKey() = Unit
}

private object QuietSpeech : SpeechInput {
    override fun availability() = SpeechAvailability.Ready
    override fun start(language: SpeechLanguage, onEvent: (SpeechEvent) -> Unit) = Unit
    override fun stop() = Unit
    override fun cancel() = Unit
    override fun downloadLanguage(language: SpeechLanguage) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatActivityTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val provider = CountingProvider()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(app.cacheDir, "chat-activity-test").apply { deleteRecursively(); mkdirs() }
        val keys = ApiKeyStore(app.getSharedPreferences("test-secrets", 0), IdentityCipher)
        keys.save("sk-ant-" + "x".repeat(30))
        val engine = ChatEngine(
            provider = provider,
            store = ChatStore.forFile(File(dir, "chat.json"), scope),
            keys = keys,
            settings = AgentdroidPrefs.forFile(File(dir, "prefs.json"), scope).ai,
            planner = PlanBuilder(
                object : ContactResolver { override suspend fun resolve(name: String) = ContactMatch.None },
                object : AppResolver { override suspend fun resolve(name: String) = AppMatch.None },
                { null },
                ZoneId::systemDefault,
            ),
            executor = object : PlanExecutor {
                override suspend fun runSilent(step: PlanStep) = StepOutcome.Failed
                override suspend fun open(step: PlanStep) = StepOutcome.Failed
                override fun whatsAppPackage(): String? = null
            },
            scope = scope,
            now = System::currentTimeMillis,
            zone = ZoneId::systemDefault,
            newId = { java.util.UUID.randomUUID().toString() },
        )
        val prefs = AgentdroidPrefs.forFile(File(dir, "prefs2.json"), scope)
        startKoin {
            modules(
                module {
                    single { engine }
                    single { keys }
                    single<SpeechInput> { QuietSpeech }
                    single { AnswerSpeaker(app) }
                    single { prefs }
                },
            )
        }
    }

    @After
    fun tearDown() {
        SafeMode.isActive = false
        runCatching { stopKoin() }
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private fun awaitCalls(expected: Int) {
        val end = System.currentTimeMillis() + 5_000
        while (provider.calls.get() < expected && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        // Give a wrong extra call time to show up.
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertEquals(expected, provider.calls.get())
    }

    @Test
    fun aSentStartIsNotSentAgainWhenTheActivityIsRecreated() {
        val scenario = ActivityScenario.launch<ChatActivity>(ChatActivity.intent(app, ChatStart.Send("hello", false)))
        awaitCalls(1)
        scenario.recreate()
        awaitCalls(1)
        scenario.close()
    }

    @Test
    fun aNewIntentIsHandledOnce() {
        val scenario = ActivityScenario.launch<ChatActivity>(ChatActivity.intent(app, ChatStart.Send("first", false)))
        awaitCalls(1)
        scenario.onActivity { it.onNewIntent(ChatActivity.intent(app, ChatStart.Send("second", false))) }
        awaitCalls(2)
        scenario.recreate()
        awaitCalls(2)
        scenario.close()
    }

    @Test
    fun safeModeRedirectsWithoutKoin() {
        stopKoin()
        SafeMode.isActive = true
        val scenario = ActivityScenario.launch<ChatActivity>(ChatActivity.intent(app, ChatStart.Keyboard))
        assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertNotNull(shadowOf(app).nextStartedActivity)
        scenario.close()
    }

    @Test
    fun theSettingsStubAlsoRedirectsInSafeMode() {
        stopKoin()
        SafeMode.isActive = true
        val scenario = ActivityScenario.launch(AiSettingsActivity::class.java)
        assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        assertTrue(shadowOf(app).nextStartedActivity != null)
        scenario.close()
    }
}
