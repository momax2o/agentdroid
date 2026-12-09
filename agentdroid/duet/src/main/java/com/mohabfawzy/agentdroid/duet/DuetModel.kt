package com.mohabfawzy.agentdroid.duet

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput

const val DUET_PACKAGE = "com.anthropic.aibo"

// Every toString below prints counts and flags only. A crash report, a Compose key error or a
// debugger line that prints one of these must never carry Duet text, titles, keys or session ids.

data class DuetMessage(val text: String, val atMillis: Long, val fromOwner: Boolean) {
    override fun toString(): String = "DuetMessage(chars=${text.length}, fromOwner=$fromOwner)"
}

/** A live reply target. Memory only: it holds the notification's own PendingIntent. */
class ReplyTarget(val action: Notification.Action, val remoteInput: RemoteInput) {
    override fun toString(): String = "ReplyTarget"
}

/**
 * One parsed Duet notification.
 * [textOnlyStamps] is true when the message has no platform timestamp of its own (the plain
 * text fallback), so "already answered" is decided by its text alone.
 */
data class DuetPost(
    val notificationKey: String,
    val sessionId: String,
    val postedAtMillis: Long,
    val title: String?,
    val messages: List<DuetMessage>,
    val otherActionTitles: List<String>,
    val reply: ReplyTarget?,
    val open: PendingIntent?,
    val textOnlyStamps: Boolean = false,
) {
    override fun toString(): String =
        "DuetPost(messages=${messages.size}, otherActions=${otherActionTitles.size}, canReply=${reply != null})"
}

/**
 * [hasNewReply] is the neutral "Claude spoke last and you have not answered it" flag.
 * [needsYou] is the red one: a new reply that asks a question or carries an approval action.
 */
data class DuetSession(
    val id: String,
    val title: String?,
    val messages: List<DuetMessage>,
    val lastPostedAtMillis: Long,
    val hasNewReply: Boolean,
    val needsYou: Boolean,
    val canReply: Boolean,
    val otherActionTitles: List<String>,
) {
    override fun toString(): String =
        "DuetSession(messages=${messages.size}, hasNewReply=$hasNewReply, needsYou=$needsYou, " +
            "canReply=$canReply, otherActions=${otherActionTitles.size})"
}

data class DuetState(
    val listenerConnected: Boolean = false,
    val sessions: List<DuetSession> = emptyList(),
) {
    val needsYouCount: Int get() = sessions.count { it.needsYou }
}

enum class ReplyResult { Sent, Gone, Failed }
