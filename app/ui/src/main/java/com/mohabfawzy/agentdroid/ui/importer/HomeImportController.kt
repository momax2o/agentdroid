package com.mohabfawzy.agentdroid.ui.importer

import androidx.compose.ui.graphics.ImageBitmap
import com.mohabfawzy.agentdroid.ai.importer.HomeScreenshotReader
import com.mohabfawzy.agentdroid.ai.importer.ReadResult
import com.mohabfawzy.agentdroid.ai.model.AiAction
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.actions
import com.mohabfawzy.agentdroid.ai.model.messageRes
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.ImportImage
import com.mohabfawzy.agentdroid.home.importer.HomeImportMapper
import com.mohabfawzy.agentdroid.home.importer.ImportUiState
import com.mohabfawzy.agentdroid.home.importer.InstalledApp
import com.mohabfawzy.agentdroid.home.importer.PickedImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The import flow's rules, with no Android in it:
 *
 * - Picking screenshots only shows them. [send] works from the consent step and nowhere else, and
 *   only once per step, so nothing reaches Claude before the owner taps Send.
 * - The plan is built and shown; nothing is written until [confirm]. [cancel] writes nothing.
 * - [confirm] writes the new home and the old one together, so [undo] can put it back exactly.
 * - Picked images live in memory only, and are dropped once they have been read or the flow is left.
 *
 * Nothing here logs: not the images, not the reply, not the key.
 */
class HomeImportController(
    private val hasKey: () -> Boolean,
    private val reader: HomeScreenshotReader,
    private val installedApps: suspend () -> List<InstalledApp>,
    private val prefs: AgentdroidPrefs,
    private val scope: CoroutineScope,
    private val newId: () -> String,
) {
    /** One picked screenshot: the image to send and a small preview to show. */
    class Picked(val image: ImportImage, val thumbnail: ImageBitmap?)

    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Loading)
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    private val picked = LinkedHashMap<Int, Picked>()
    private var nextId = 0
    private var readJob: Job? = null

    /** Opens the flow: the key notice when there is no key, otherwise the instructions. */
    fun start() {
        _state.value = if (hasKey()) ImportUiState.Intro else ImportUiState.NeedsKey
    }

    /** The owner may have added a key in the Claude settings, or removed it. */
    fun refreshKey() {
        when (_state.value) {
            ImportUiState.NeedsKey -> if (hasKey()) _state.value = ImportUiState.Intro
            ImportUiState.Intro -> if (!hasKey()) _state.value = ImportUiState.NeedsKey
            else -> Unit
        }
    }

    /** Adds picked screenshots (at most [MAX_IMAGES]) and shows the consent step. Sends nothing. */
    fun onPicked(sources: List<Picked>) {
        val s = _state.value
        if (s !is ImportUiState.Intro && s !is ImportUiState.Consent) return
        for (source in sources) {
            if (picked.size >= MAX_IMAGES) break
            picked[nextId++] = source
        }
        _state.value = if (picked.isEmpty()) ImportUiState.Intro else consent()
    }

    fun remove(id: Int) {
        if (_state.value !is ImportUiState.Consent) return
        picked.remove(id)
        _state.value = if (picked.isEmpty()) ImportUiState.Intro else consent()
    }

    /** The one place images leave the phone. Only from the consent step. */
    fun send() {
        if (_state.value !is ImportUiState.Consent || picked.isEmpty()) return
        val images = picked.values.map { it.image }
        // Leave the consent step first, so a second tap finds nothing to send.
        _state.value = ImportUiState.Reading
        readJob = scope.launch {
            when (val result = reader.read(images)) {
                is ReadResult.Success -> {
                    val plan = HomeImportMapper.plan(
                        detected = result.home,
                        installed = installedApps(),
                        current = prefs.layout.first(),
                        currentSettings = prefs.settings.first(),
                        newId = newId,
                    )
                    picked.clear()
                    _state.value = ImportUiState.Report(plan)
                }
                is ReadResult.Failure -> _state.value = importFailure(result.error)
                ReadResult.Unreadable -> _state.value = ImportUiState.Unreadable
            }
        }
    }

    /** Writes the plan. Only from the report, and only when something usable was read. */
    fun confirm() {
        val s = _state.value as? ImportUiState.Report ?: return
        if (!s.plan.hasChanges) return
        _state.value = ImportUiState.Reading
        scope.launch {
            try {
                prefs.applyImport(s.plan.settings, s.plan.layout)
                _state.value = ImportUiState.Applied(s.plan)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The write is one atomic update: it either happened or it did not. Show the report again.
                _state.value = s
            }
        }
    }

    fun undo() {
        if (_state.value !is ImportUiState.Applied) return
        scope.launch {
            prefs.undoImport()
            _state.value = ImportUiState.Undone
        }
    }

    /** Leaves the current step without writing anything, and forgets the picked images. */
    fun cancel() {
        readJob?.cancel()
        picked.clear()
        _state.value = if (hasKey()) ImportUiState.Intro else ImportUiState.NeedsKey
    }

    /** After a failure the images are still here: show the consent step again, so sending is a fresh tap. */
    fun retry() {
        _state.value = if (picked.isEmpty()) ImportUiState.Intro else consent()
    }

    /** True when Back was used up stepping out of a step; false when the screen should close. */
    fun back(): Boolean = when (_state.value) {
        is ImportUiState.Consent, is ImportUiState.Report, is ImportUiState.Failed, ImportUiState.Unreadable -> {
            cancel()
            true
        }
        ImportUiState.Reading -> {
            readJob?.cancel()
            _state.value = if (picked.isEmpty()) ImportUiState.Intro else consent()
            true
        }
        else -> false
    }

    private fun consent() = ImportUiState.Consent(picked.map { (id, p) -> PickedImage(id, p.thumbnail) })

    companion object {
        const val MAX_IMAGES = 10
    }
}

/** A failure as the import screen shows it: the same fixed messages the orb uses, no text from Claude. */
internal fun importFailure(error: AiError): ImportUiState.Failed {
    val message = error.messageRes()
    val actions = error.actions()
    return ImportUiState.Failed(
        messageRes = message.res,
        args = message.args,
        canRetry = AiAction.Retry in actions || AiAction.TryAgain in actions,
        opensClaudeSettings = AiAction.OpenSettings in actions,
    )
}
