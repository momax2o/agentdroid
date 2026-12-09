package com.mohabfawzy.agentdroid.ui.ai

import android.content.Context
import android.content.Intent
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import kotlinx.coroutines.flow.Flow

/**
 * "Ask Claude" for a search query: opens the chat with [query] sent. [available] follows the
 * AI switch in settings, so a surface can hide the entry when Claude is off.
 */
class AskClaudeEntry(private val prefs: AgentdroidPrefs) {
    val available: Flow<Boolean> = prefs.aiEnabled

    fun ask(context: Context, query: String) {
        val intent = ChatActivity.intent(context, ChatStart.Send(query.trim(), false))
        // A search surface is not always an Activity context.
        context.startActivity(if (context is android.app.Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
