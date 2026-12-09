package com.mohabfawzy.agentdroid.ui.ai

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import com.mohabfawzy.agentdroid.ai.R as AiR
import com.mohabfawzy.agentdroid.ai.api.ConnectionTestResult
import com.mohabfawzy.agentdroid.ai.api.testConnection
import com.mohabfawzy.agentdroid.ai.chat.ChatEngine
import com.mohabfawzy.agentdroid.ai.chat.summarizeUsage
import com.mohabfawzy.agentdroid.ai.model.AiProvider
import com.mohabfawzy.agentdroid.ai.model.ChatData
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.ai.store.ChatStore
import com.mohabfawzy.agentdroid.ai.store.KeyRead
import com.mohabfawzy.agentdroid.ai.store.SaveResult
import com.mohabfawzy.agentdroid.ai.ui.AiSettingsCallbacks
import com.mohabfawzy.agentdroid.ai.ui.AiSettingsContent
import com.mohabfawzy.agentdroid.ai.ui.AiSettingsState
import com.mohabfawzy.agentdroid.ai.ui.ReplacePrompt
import com.mohabfawzy.agentdroid.ai.ui.TestState
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.safemode.SafeModeActivity
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSession
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSignInActivity
import com.mohabfawzy.agentdroid.ui.artifacts.ClaudeOrigin
import com.mohabfawzy.agentdroid.ui.artifacts.CookieArtifactSession
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * The Claude settings. The key store is opened off the main thread (Keystore and disk work), and the
 * key is only ever shown as its last four characters. Nothing here logs the key or the pasted text.
 */
class AiSettingsActivity : ComponentActivity(), KoinComponent {
    private class Deps(
        val keys: ApiKeyStore,
        val engine: ChatEngine,
        val store: ChatStore,
        val provider: AiProvider,
        val prefs: AgentdroidPrefs,
        val handoff: AppHandoff,
    )

    private var deps by mutableStateOf<Deps?>(null)
    private var keyLastFour by mutableStateOf<String?>(null)
    private var keyLocked by mutableStateOf(false)
    private var notInstalled by mutableStateOf<Set<AskTarget>>(emptySet())
    private var test by mutableStateOf<TestState>(TestState.Idle)
    private var replacePrompt by mutableStateOf<ReplacePrompt?>(null)
    private var artifactsSignedIn by mutableStateOf(false)
    private val artifactSession: ArtifactSession = CookieArtifactSession {
        CookieManager.getInstance().getCookie(ClaudeOrigin)
    }

    /** The pasted key while the owner decides about replacing the saved one. Dropped on any answer. */
    private var pendingKey: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        if (SafeModeActivity.redirectIfActive(this)) {
            super.onCreate(null)
            return
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = Deps(get(), get(), get(), get(), get(), get())
            deps = loaded
            notInstalled = missingApps(loaded.handoff)
            refreshKey(loaded.keys)
        }
        setContent {
            GlassMaterialTheme {
                val d = deps
                val settings by remember(d) { d?.prefs?.ai ?: emptyFlow() }.collectAsState(initial = AiSettings())
                val data by remember(d) { d?.store?.data ?: emptyFlow() }.collectAsState(initial = ChatData())
                val usage = summarizeUsage(data.usage, YearMonth.now(ZoneId.systemDefault()).toString())
                AiSettingsContent(
                    state = AiSettingsState(
                        keyLastFour, settings, usage, test, replacePrompt, keyLocked, notInstalled,
                        artifactsSignedIn = artifactsSignedIn,
                    ),
                    callbacks = AiSettingsCallbacks(
                        onArtifactsSignIn = { startActivity(ArtifactSignInActivity.intent(this)) },
                        onArtifactsSignOut = ::signOutOfArtifacts,
                        onPasteKey = ::pasteKey,
                        onRemoveKey = ::removeKey,
                        onTest = ::testConnection,
                        onModel = { id -> update { it.copy(model = id) } },
                        onDefaultTarget = { t -> update { it.copy(defaultTarget = t) } },
                        onVoiceInput = { v -> update { it.copy(voiceInput = v) } },
                        onLanguage = { l -> update { it.copy(speechLanguage = l) } },
                        onSpeak = { on -> update { it.copy(speakAnswers = on) } },
                        onClearHistory = ::clearHistory,
                        onBack = ::finish,
                        onConfirmReplace = {
                            val key = pendingKey
                            pendingKey = null
                            replacePrompt = null
                            if (key != null) save(key)
                        },
                        onDismissReplace = {
                            pendingKey = null
                            replacePrompt = null
                        },
                    ),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The owner may have installed an app while this screen was in the background.
        deps?.let { notInstalled = missingApps(it.handoff) }
        artifactsSignedIn = artifactSession.isSignedIn()
    }

    private fun signOutOfArtifacts() {
        lifecycleScope.launch {
            artifactSession.signOut()
            artifactsSignedIn = artifactSession.isSignedIn()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingKey = null
    }

    private fun missingApps(handoff: AppHandoff): Set<AskTarget> =
        AskTarget.entries.filterNot { handoff.isInstalled(it) }.toSet()

    private fun update(transform: (AiSettings) -> AiSettings) {
        val d = deps ?: return
        lifecycleScope.launch { d.prefs.updateAi(transform) }
    }

    private suspend fun refreshKey(keys: ApiKeyStore) {
        val read = withContext(Dispatchers.IO) { keys.read() }
        when (read) {
            is KeyRead.Found -> { keyLastFour = read.key.takeLast(4); keyLocked = false }
            KeyRead.Locked -> { keyLastFour = null; keyLocked = true }
            KeyRead.None -> { keyLastFour = null; keyLocked = false }
        }
    }

    private fun pasteKey() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this)?.toString().orEmpty() else ""
        val candidate = text.trim()
        val old = keyLastFour
        if (old != null && candidate.length >= MIN_KEY_LENGTH) {
            // Never show the pasted text itself: only its last four characters.
            pendingKey = candidate
            replacePrompt = ReplacePrompt(oldLastFour = old, newLastFour = candidate.takeLast(4))
        } else {
            save(candidate)
        }
    }

    private fun save(candidate: String) {
        val d = deps ?: return
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { d.keys.save(candidate) }
            when (result) {
                SaveResult.Saved -> {
                    val cleared = clearClipboard()
                    withContext(Dispatchers.IO) { d.engine.newChat() }
                    refreshKey(d.keys)
                    toast(if (cleared) AiR.string.ai_settings_key_saved else AiR.string.ai_settings_key_saved_kept)
                }
                SaveResult.NotAValidKey -> toast(AiR.string.ai_settings_key_invalid)
                SaveResult.WriteFailed -> toast(AiR.string.ai_settings_key_write_failed)
            }
        }
    }

    /** True only when the clipboard really was cleared (API 28+). */
    private fun clearClipboard(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).clearPrimaryClip()
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun removeKey() {
        val d = deps ?: return
        lifecycleScope.launch {
            val removed = withContext(Dispatchers.IO) { d.keys.remove() }
            refreshKey(d.keys)
            if (!removed) toast(AiR.string.ai_settings_key_write_failed)
        }
    }

    /** Runs only from a tap on Test connection. */
    private fun testConnection() {
        val d = deps ?: return
        if (test == TestState.Running) return
        test = TestState.Running
        lifecycleScope.launch {
            val model = d.prefs.ai.first().model
            val result = d.provider.testConnection(model)
            if (result is ConnectionTestResult.Ok) {
                d.store.addUsage(YearMonth.now(ZoneId.systemDefault()).toString(), result.model, result.usage)
            }
            test = TestState.Done(result)
        }
    }

    private fun clearHistory() {
        val d = deps ?: return
        lifecycleScope.launch {
            d.engine.clearHistory()
            toast(AiR.string.ai_settings_cleared)
        }
    }

    private fun toast(@StringRes res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private companion object {
        /** Mirrors the key store's minimum; shorter text cannot be a key, so it goes straight to save and is rejected. */
        const val MIN_KEY_LENGTH = 20
    }
}
