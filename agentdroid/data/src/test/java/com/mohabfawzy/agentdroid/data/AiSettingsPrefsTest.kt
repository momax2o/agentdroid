package com.mohabfawzy.agentdroid.data

import androidx.datastore.core.DataStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** File-backed tests write at most once per file (see [AgentdroidPrefsTest]); the rest use a fake. */
class AiSettingsPrefsTest {
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<Job>()

    private class FakeStore : DataStore<AgentdroidData> {
        private val state = MutableStateFlow(AgentdroidData())
        override val data: Flow<AgentdroidData> = state
        override suspend fun updateData(transform: suspend (t: AgentdroidData) -> AgentdroidData): AgentdroidData {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    @Before
    fun setUp() {
        dir = File.createTempFile("agentdroid-ai-prefs", "").also {
            it.delete()
            it.mkdirs()
        }
        file = File(dir, "agentdroid_settings.json")
    }

    @After
    fun tearDown() {
        runBlocking {
            scopes.forEach { it.cancelAndJoin() }
            scopes.clear()
        }
        dir.deleteRecursively()
    }

    private fun newScope(): CoroutineScope {
        val job = SupervisorJob()
        scopes += job
        return CoroutineScope(Dispatchers.IO + job)
    }

    @Test
    fun defaultsAreOpusOnDeviceAutoSpeak() {
        val ai = AiSettings()
        assertEquals("claude-opus-5-5", ai.model)
        assertEquals(VoiceInput.OnDevice, ai.voiceInput)
        assertEquals(SpeechLanguage.Auto, ai.speechLanguage)
        assertEquals(true, ai.speakAnswers)
        assertEquals(AskTarget.Agentdroid, ai.defaultTarget)
        assertEquals(ai, AgentdroidData().ai)
    }

    @Test
    fun oldFileWithoutAiKeyLoadsDefaults() = runBlocking {
        // Plan 3 shape: no "ai" key at all.
        file.writeText(
            """{"schemaVersion":1,"settings":{"aiEnabled":false,"dockSize":5},"layout":{"today":["s1"],"seeded":true}}""",
        )
        val prefs = AgentdroidPrefs.forFile(file, newScope())
        assertEquals(AiSettings(), prefs.ai.first())
        assertEquals(false, prefs.settings.first().aiEnabled)
        assertEquals(5, prefs.settings.first().dockSize)
        assertEquals(listOf("s1"), prefs.layout.first().today)
    }

    @Test
    fun oldAiSettingsWithoutBackendDecodeToAgentdroid() = runBlocking {
        file.writeText(
            """{"schemaVersion":1,"ai":{"model":"claude-haiku-5-5","voiceInput":"WisprFlow"}}""",
        )
        val ai = AgentdroidPrefs.forFile(file, newScope()).ai.first()
        assertEquals(AskTarget.Agentdroid, ai.defaultTarget)
        assertEquals(VoiceInput.WisprFlow, ai.voiceInput)
    }

    private fun decode(ai: String): AiSettings = runBlocking {
        file.writeText("""{"schemaVersion":1,"ai":$ai}""")
        AgentdroidPrefs.forFile(file, newScope()).ai.first()
    }

    @Test
    fun oldBackendApiMapsToAgentdroid() {
        assertEquals(AskTarget.Agentdroid, decode("""{"model":"claude-haiku-5-5","backend":"Api"}""").defaultTarget)
    }

    @Test
    fun oldBackendClaudeAppMapsToClaudeApp() {
        val ai = decode("""{"model":"claude-haiku-5-5","backend":"ClaudeApp"}""")
        assertEquals(AskTarget.ClaudeApp, ai.defaultTarget)
        assertEquals("claude-haiku-5-5", ai.model)
    }

    @Test
    fun aNewDefaultTargetWinsOverAnOldBackend() {
        assertEquals(AskTarget.MausBot, decode("""{"defaultTarget":"MausBot","backend":"ClaudeApp"}""").defaultTarget)
    }

    @Test
    fun aNewDefaultTargetReadsBack() {
        assertEquals(AskTarget.ChatGpt, decode("""{"defaultTarget":"ChatGpt"}""").defaultTarget)
    }

    @Test
    fun updateAiPersists() = runBlocking {
        val changed = AiSettings(
            model = "claude-haiku-5-5",
            voiceInput = VoiceInput.WisprFlow,
            speechLanguage = SpeechLanguage.ArabicEgypt,
            speakAnswers = false,
            defaultTarget = AskTarget.ChatGpt,
        )
        // In memory: the update is visible to the flow and leaves the other sections alone.
        val fake = AgentdroidPrefs(FakeStore())
        fake.updateAi { changed }
        assertEquals(changed, fake.ai.first())
        assertEquals(HomeSettings(), fake.settings.first())

        // On disk: one write, then a fresh store reads it back.
        AgentdroidPrefs.forFile(file, newScope()).updateAi { changed }
        scopes.forEach { it.cancelAndJoin() }
        scopes.clear()
        assertEquals(changed, AgentdroidPrefs.forFile(file, newScope()).ai.first())
    }
}
