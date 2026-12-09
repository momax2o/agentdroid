package com.mohabfawzy.agentdroid.ui.duet

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface DuetSheetRequest {
    data object List : DuetSheetRequest
    data class Session(val id: String, val fromList: Boolean) : DuetSheetRequest
}

/** What the Duet sheet should show. A state flow, so nothing polls. */
class DuetSheetController {
    private val _request = MutableStateFlow<DuetSheetRequest?>(null)
    val request: StateFlow<DuetSheetRequest?> = _request.asStateFlow()

    fun showList() {
        _request.value = DuetSheetRequest.List
    }

    fun showSession(id: String) {
        _request.update { DuetSheetRequest.Session(id, fromList = it is DuetSheetRequest.List) }
    }

    fun close() {
        _request.value = null
    }
}
