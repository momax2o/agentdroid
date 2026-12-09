package com.mohabfawzy.agentdroid.ui.importer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.lifecycleScope
import com.mohabfawzy.agentdroid.ai.importer.ClaudeScreenshotReader
import com.mohabfawzy.agentdroid.ai.store.ApiKeyStore
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.home.importer.ImportUiState
import com.mohabfawzy.agentdroid.home.importer.InstalledApp
import com.mohabfawzy.agentdroid.home.importer.ui.ImportCallbacks
import com.mohabfawzy.agentdroid.home.importer.ui.ImportScreen
import com.mohabfawzy.agentdroid.safemode.SafeModeActivity
import com.mohabfawzy.agentdroid.ui.ai.AiSettingsActivity
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * Import the home screen from screenshots (spec 8.10). The owner picks screenshots, agrees on the
 * consent step, reads the report and confirms. All the rules are in [HomeImportController]; this
 * class only wires Android to it. Nothing here logs the images, the reply or the key.
 */
class HomeImportActivity : ComponentActivity(), KoinComponent {
    private var controller by mutableStateOf<HomeImportController?>(null)

    private val picker = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(HomeImportController.MAX_IMAGES),
    ) { uris ->
        val c = controller ?: return@registerForActivityResult
        lifecycleScope.launch {
            val loaded = uris.mapNotNull { ImportImageLoader.load(contentResolver, it) }
            c.onPicked(loaded)
        }
    }

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (controller?.back() != true) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (SafeModeActivity.redirectIfActive(this)) {
            super.onCreate(null)
            return
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, back)

        // The key store does Keystore and disk work: open it off the main thread.
        lifecycleScope.launch(Dispatchers.IO) {
            val keys: ApiKeyStore = get()
            val prefs: AgentdroidPrefs = get()
            val search: SearchService = get()
            val repository: SavableSearchableRepository = get()
            val built = HomeImportController(
                hasKey = { keys.hasKey.value },
                reader = ClaudeScreenshotReader(get()),
                installedApps = { installedApps(search, repository) },
                prefs = prefs,
                scope = lifecycleScope,
                newId = { UUID.randomUUID().toString() },
            )
            built.start()
            controller = built
        }

        setContent {
            GlassMaterialTheme {
                val c = controller
                val state by remember(c) { c?.state ?: MutableStateFlow<ImportUiState>(ImportUiState.Loading) }.collectAsState()
                ImportScreen(
                    state = state,
                    callbacks = ImportCallbacks(
                        onPick = ::pick,
                        onRemove = { c?.remove(it) },
                        onSend = { c?.send() },
                        onConfirm = { c?.confirm() },
                        onCancel = { c?.cancel() },
                        onUndo = { c?.undo() },
                        onRetry = { c?.retry() },
                        onOpenClaudeSettings = { startActivity(Intent(this, AiSettingsActivity::class.java)) },
                        onClose = ::finish,
                    ),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The owner may have added a key in the Claude settings.
        controller?.refreshKey()
    }

    private fun pick() {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Every installed app Home may show: the same set the drawer lists (hidden apps left out). */
    private suspend fun installedApps(search: SearchService, repository: SavableSearchableRepository): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            val apps = withTimeoutOrNull(LOAD_TIMEOUT_MILLIS) {
                search.getAllApps().first { it.standardProfileApps.isNotEmpty() }
            } ?: return@withContext emptyList()
            val hidden = repository.getKeys(
                maxVisibility = VisibilityLevel.SearchOnly,
                includeTypes = listOf("app"),
            ).first().toSet()
            (apps.standardProfileApps + apps.workProfileApps + apps.privateSpaceApps)
                .filter { it.key !in hidden }
                .map { InstalledApp(it.key, it.labelOverride ?: it.label) }
        }

    private companion object {
        const val LOAD_TIMEOUT_MILLIS = 10_000L
    }
}
