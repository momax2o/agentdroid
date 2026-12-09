package com.mohabfawzy.agentdroid.ui.ai

import android.content.Context
import android.content.Intent
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * "Ask Claude" for a search query: opens the chat with [query] sent, or hands [query] to the app the
 * owner picked. [available] follows the AI switch in settings, so a surface can hide the entry when
 * Claude is off; [target] follows the "Send to by default" choice.
 */
class AskClaudeEntry(
    val available: Flow<Boolean>,
    settings: Flow<AiSettings>,
    private val handoff: AppHandoff,
) {
    constructor(prefs: AgentdroidPrefs, handoff: AppHandoff) : this(prefs.aiEnabled, prefs.ai, handoff)

    val target: Flow<AskTarget> = settings.map { it.defaultTarget }.distinctUntilChanged()

    fun ask(context: Context, query: String, target: AskTarget = AskTarget.Agentdroid) {
        if (target != AskTarget.Agentdroid) {
            handoff.send(target, query.trim())
            return
        }
        val intent = ChatActivity.intent(context, ChatStart.Send(query.trim(), false))
        // A search surface is not always an Activity context.
        context.startActivity(if (context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
