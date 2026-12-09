package com.mohabfawzy.agentdroid.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Home settings and layout, in the one DataStore file `agentdroid_settings.json`.
 * Reads never throw: a missing or unreadable file gives defaults.
 */
class AgentdroidPrefs(private val store: DataStore<AgentdroidData>) {
    val settings: Flow<HomeSettings> = store.data.map { it.settings }.distinctUntilChanged()
    val layout: Flow<HomeLayout> = store.data.map { it.layout }.distinctUntilChanged()
    val ai: Flow<AiSettings> = store.data.map { it.ai }.distinctUntilChanged()
    val importUndo: Flow<ImportUndo?> = store.data.map { it.importUndo }.distinctUntilChanged()
    val aiEnabled: Flow<Boolean> = settings.map { it.aiEnabled }.distinctUntilChanged()
    val artifacts: Flow<List<PinnedArtifactEntry>> = store.data.map { it.artifacts }.distinctUntilChanged()

    suspend fun updateSettings(transform: (HomeSettings) -> HomeSettings) {
        store.updateData { it.copy(settings = transform(it.settings)) }
    }

    suspend fun updateLayout(transform: (HomeLayout) -> HomeLayout) {
        store.updateData { it.copy(layout = transform(it.layout)) }
    }

    suspend fun updateAi(transform: (AiSettings) -> AiSettings) {
        store.updateData { it.copy(ai = transform(it.ai)) }
    }

    /**
     * Writes an imported home and keeps the previous settings and layout for [undoImport], in one
     * update: either both happen or neither does.
     */
    suspend fun applyImport(settings: HomeSettings, layout: HomeLayout) {
        store.updateData { it.copy(settings = settings, layout = layout, importUndo = ImportUndo(it.settings, it.layout)) }
    }

    /** Puts back what [applyImport] replaced and forgets it. False when there is nothing to undo. */
    suspend fun undoImport(): Boolean {
        var undone = false
        store.updateData { data ->
            val undo = data.importUndo ?: return@updateData data
            undone = true
            data.copy(settings = undo.settings, layout = undo.layout, importUndo = null)
        }
        return undone
    }

    suspend fun updateArtifacts(transform: (List<PinnedArtifactEntry>) -> List<PinnedArtifactEntry>) {
        store.updateData { it.copy(artifacts = transform(it.artifacts)) }
    }

    suspend fun setAiEnabled(enabled: Boolean) {
        updateSettings { it.copy(aiEnabled = enabled) }
    }

    companion object {
        private const val TAG = "AgentdroidPrefs"

        /** File: `dataStoreFile("agentdroid_settings.json")`. */
        fun create(context: Context, scope: CoroutineScope): AgentdroidPrefs =
            forFile(context.dataStoreFile(AgentdroidStorage.DATASTORE_NAME + ".json"), scope)

        fun forFile(file: File, scope: CoroutineScope): AgentdroidPrefs =
            AgentdroidPrefs(
                DataStoreFactory.create(
                    serializer = AgentdroidDataSerializer,
                    corruptionHandler = ReplaceFileCorruptionHandler { backUpAndReset(file) },
                    scope = scope,
                    produceFile = { file },
                ),
            )

        /**
         * On a corrupt file: keep a copy next to it (`<name>.bak`, excluded from
         * backup), note that it happened, and fall back to defaults; the layout
         * is re-seeded afterwards. Nothing about the file's content is logged.
         *
         * The bad file is deleted once it is safe in the .bak: DataStore then
         * writes the defaults to a fresh file, which also works on hosts whose
         * `File.renameTo` cannot replace an existing file (Windows unit tests).
         */
        private fun backUpAndReset(file: File): AgentdroidData {
            try {
                file.copyTo(File(file.path + ".bak"), overwrite = true)
                file.delete()
                Log.w(TAG, "Home data was unreadable; kept a .bak copy and reset to defaults")
            } catch (_: Exception) {
                Log.w(TAG, "Home data was unreadable and could not be backed up; reset to defaults")
            }
            return AgentdroidData()
        }
    }
}
