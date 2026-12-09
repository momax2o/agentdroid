package com.mohabfawzy.agentdroid.duet

import android.app.PendingIntent
import android.service.notification.StatusBarNotification
import com.mohabfawzy.agentdroid.core.NotificationTap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Duet sessions, in memory only: they exist while their notifications are live, and on
 * listener disconnect everything is cleared. Nothing here polls or logs. The tap callbacks
 * arrive on several threads, so one lock guards every mutation and the state is published
 * inside it.
 */
class DuetStore : NotificationTap {
    private val lock = Any()
    private var posts: Map<String, DuetPost> = emptyMap()
    private var answered: Map<String, AnsweredMessage> = emptyMap()
    private var connected = false
    private val _state = MutableStateFlow(DuetState())

    val state: StateFlow<DuetState> = _state

    override fun onConnected(active: List<StatusBarNotification>) {
        val parsed = active.mapNotNull { parseOrNull(it) }.associateBy { it.notificationKey }
        synchronized(lock) {
            posts = parsed
            connected = true
            publish()
        }
    }

    override fun onPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != DUET_PACKAGE) return
        val post = parseOrNull(sbn)
        synchronized(lock) {
            // An update that no longer parses (no text) replaces the old post by removing it.
            posts = if (post != null) posts + (post.notificationKey to post) else posts - sbn.key
            publish()
        }
    }

    override fun onRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName != DUET_PACKAGE) return
        synchronized(lock) {
            if (sbn.key !in posts) return
            posts = posts - sbn.key
            publish()
        }
    }

    override fun onDisconnected() {
        synchronized(lock) {
            posts = emptyMap()
            answered = emptyMap()
            connected = false
            publish()
        }
    }

    /**
     * The owner answered this session: remember which Claude message that answered. A repost
     * of the same message stays answered; any other Claude message is new again. [atMillis] is
     * the phone's clock at the send and is not compared with Duet's stamps.
     */
    @Suppress("UNUSED_PARAMETER")
    fun markReplied(sessionId: String, atMillis: Long) {
        synchronized(lock) {
            val record = lastClaudeMessage(posts.values.filter { it.sessionId == sessionId }) ?: return
            answered = answered + (sessionId to record)
            publish()
        }
    }

    /** From the newest post of the session that has one. */
    fun replyTarget(sessionId: String): ReplyTarget? = synchronized(lock) {
        posts.values.filter { it.sessionId == sessionId && it.reply != null }
            .maxByOrNull { it.postedAtMillis }?.reply
    }

    /** The newest post's contentIntent. */
    fun openIntent(sessionId: String): PendingIntent? = synchronized(lock) {
        posts.values.filter { it.sessionId == sessionId }.maxByOrNull { it.postedAtMillis }?.open
    }

    private fun parseOrNull(sbn: StatusBarNotification): DuetPost? =
        try {
            DuetParser.parse(sbn)
        } catch (_: Exception) {
            null
        }

    // Callers hold [lock].
    private fun publish() {
        val sessions = buildSessions(posts.values, answered)
        _state.value = DuetState(listenerConnected = connected, sessions = sessions)
    }
}
