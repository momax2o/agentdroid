package com.mohabfawzy.agentdroid.home.importer

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap

/** A screenshot the owner picked. Only a small preview lives here; the bytes stay with the controller. */
data class PickedImage(val id: Int, val thumbnail: ImageBitmap?)

/** What the import screen shows. Each step names what has and has not happened to the owner's data. */
sealed interface ImportUiState {
    /** Opening: the key store is being read. */
    data object Loading : ImportUiState

    /** No Claude key is set: say so, the way the orb does. */
    data object NeedsKey : ImportUiState

    /** Instructions and the picker. Nothing picked, nothing sent. */
    data object Intro : ImportUiState

    /** Images picked and shown; nothing sent until the owner taps Send. */
    data class Consent(val images: List<PickedImage>) : ImportUiState

    data object Reading : ImportUiState

    /** The plan and its report. Nothing has been written. */
    data class Report(val plan: ImportPlan) : ImportUiState

    /** Confirmed: written, and Undo is on offer. */
    data class Applied(val plan: ImportPlan) : ImportUiState

    data object Undone : ImportUiState

    /** [messageRes] and [args] are a fixed message, never text from Claude. */
    data class Failed(
        @StringRes val messageRes: Int,
        val args: List<Any> = emptyList(),
        val canRetry: Boolean = true,
        val opensClaudeSettings: Boolean = false,
    ) : ImportUiState

    /** Claude answered outside the schema. */
    data object Unreadable : ImportUiState
}
