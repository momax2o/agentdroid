package com.mohabfawzy.agentdroid.ui.duet

import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.mohabfawzy.agentdroid.duet.DuetAccess
import com.mohabfawzy.agentdroid.duet.DuetActions
import com.mohabfawzy.agentdroid.duet.DuetStore
import com.mohabfawzy.agentdroid.duet.ReplyResult
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import de.mm20.launcher2.notifications.NotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/**
 * [DuetSource] over the in-memory [DuetStore]. Access is re-read only when asked (Home resume):
 * nothing polls. Nothing here logs or keeps notification text.
 */
class NotificationDuetSource(
    private val context: Context,
    private val store: DuetStore,
    private val actions: DuetActions,
) : DuetSource {
    private val accessEnabled = MutableStateFlow(DuetAccess.isEnabled(context))

    override val state: Flow<DuetUiState> = combine(store.state, accessEnabled) { duet, access ->
        if (access || duet.listenerConnected) DuetUiState.Live(duet.sessions) else DuetUiState.AccessOff
    }

    override suspend fun reply(sessionId: String, text: String): ReplyResult =
        withContext(Dispatchers.Main.immediate) { actions.reply(sessionId, text) }

    override fun openInClaude(sessionId: String) {
        if (!actions.open(sessionId)) {
            Toast.makeText(context, R.string.duet_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun openAccessSettings() {
        context.startActivity(accessSettingsIntent())
    }

    override fun refreshAccess() {
        accessEnabled.value = DuetAccess.isEnabled(context)
    }

    internal fun accessSettingsIntent(): Intent =
        DuetAccess.settingsIntent(context, NotificationService::class.java.name)
}
