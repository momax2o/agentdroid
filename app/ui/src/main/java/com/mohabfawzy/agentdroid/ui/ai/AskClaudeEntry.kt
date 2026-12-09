package com.mohabfawzy.agentdroid.ui.ai

import android.content.Context
import android.content.Intent
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.ClaudeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * "Ask Claude" for a search query: opens the chat with [query] sent, or, in Claude app mode,
 * hands [query] to the Claude app. [available] follows the AI switch in settings, so a surface can
 * hide the entry when Claude is off; [backend] follows the "Ask Claude with" choice.
 */
class AskClaudeEntry(
    val available: Flow<Boolean>,
    settings: Flow<AiSettings>,
    private val handoff: ClaudeAppHandoff,
) {
    constructor(prefs: AgentdroidPrefs, handoff: ClaudeAppHandoff) : this(prefs.aiEnabled, prefs.ai, handoff)

    val backend: Flow<ClaudeBackend> = settings.map { it.backend }.distinctUntilChanged()

    fun ask(context: Context, query: String, backend: ClaudeBackend = ClaudeBackend.Api) {
        if (backend == ClaudeBackend.ClaudeApp) {
            handoff.send(query.trim())
            return
        }
        val intent = ChatActivity.intent(context, ChatStart.Send(query.trim(), false))
        // A search surface is not always an Activity context.
        context.startActivity(if (context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
