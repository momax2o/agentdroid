package com.mohabfawzy.agentdroid.duet

import android.service.notification.StatusBarNotification
import java.security.MessageDigest

/**
 * Session identity (R4), first that applies:
 *  1. `Notification.shortcutId` (public conversation API)
 *  2. a non-blank String extra whose key starts with [HINT_PREFIX] and contains "session"
 *     (case-insensitive), matching keys taken in sorted order. An optional hint only.
 *  3. `sbn.key`
 *
 * The result is opaque: the rule that matched plus a short SHA-256 of its value, so the raw
 * Anthropic value or notification key never becomes a list key, a semantics label or an id
 * that could be printed. No other Anthropic extra is read.
 */
object DuetSessionKey {
    const val HINT_PREFIX = "com.anthropic.claude.notification.extra."

    fun of(sbn: StatusBarNotification): String {
        val (rule, value) = try {
            chosen(sbn)
        } catch (_: Exception) {
            "key" to sbn.key.orEmpty()
        }
        return "$rule:${shortHash(value)}"
    }

    private fun chosen(sbn: StatusBarNotification): Pair<String, String> {
        val notification = sbn.notification
        notification.shortcutId?.takeIf { it.isNotBlank() }?.let { return "shortcut" to it }
        val extras = notification.extras
        if (extras != null) {
            val keys = extras.keySet()
                .filter { it.startsWith(HINT_PREFIX) && it.contains("session", ignoreCase = true) }
                .sorted()
            for (key in keys) {
                @Suppress("DEPRECATION")
                val value = extras.get(key) as? String
                if (!value.isNullOrBlank()) return "hint" to value
            }
        }
        return "key" to sbn.key.orEmpty()
    }

    private fun shortHash(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
}
