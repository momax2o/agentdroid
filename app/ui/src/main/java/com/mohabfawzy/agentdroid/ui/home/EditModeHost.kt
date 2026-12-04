package com.mohabfawzy.agentdroid.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Whether Home is being edited. Entering locks the scaffold (no drawer, no
 * gestures, search bar hidden); leaving unlocks it. [lock] and [unlock] are the
 * scaffold's `lock(hideSearchBar = true)` / `unlock()`, which suspend, so they
 * run in [scope].
 */
@Stable
class EditModeController(
    private val scope: CoroutineScope,
    private val lock: suspend () -> Unit,
    private val unlock: suspend () -> Unit,
) {
    var active: Boolean by mutableStateOf(false)
        private set

    fun enter() {
        if (active) return
        active = true
        scope.launch { lock() }
    }

    fun exit() {
        if (!active) return
        active = false
        scope.launch { unlock() }
    }
}

/**
 * Plan 3 Task 6 replaces this stub with the edit-mode chrome (title bar, Done,
 * Wallpaper / Widgets / Pages / Settings). For now it draws [content] and lets
 * Back leave edit mode.
 */
@Composable
fun EditModeHost(controller: EditModeController, content: @Composable () -> Unit) {
    BackHandler(enabled = controller.active) { controller.exit() }
    Box { content() }
}
