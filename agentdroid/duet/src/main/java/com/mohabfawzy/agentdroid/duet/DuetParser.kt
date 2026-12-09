package com.mohabfawzy.agentdroid.duet

import android.app.Notification
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/**
 * Turns one Duet notification into a [DuetPost]. Never logs, and never throws: another app's
 * extras can be malformed, and an exception message built from them could carry its text.
 */
object DuetParser {

    fun parse(sbn: StatusBarNotification): DuetPost? {
        // Check the package before touching any extras.
        if (sbn.packageName != DUET_PACKAGE) return null
        return try {
            parseOrThrow(sbn)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseOrThrow(sbn: StatusBarNotification): DuetPost? {
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val extras = notification.extras

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val messages = mutableListOf<DuetMessage>()
        var textOnlyStamps = false
        if (style != null) {
            val user = style.user
            for (message in style.messages) {
                val text = message.text?.toString()
                if (text.isNullOrBlank()) continue
                val person = message.person
                val fromOwner = person == null ||
                    (person.key == user.key && person.name?.toString() == user.name?.toString())
                messages += DuetMessage(text, message.timestamp, fromOwner)
            }
        }
        if (messages.isEmpty()) {
            val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT).nonBlank()
                ?: extras.getCharSequence(Notification.EXTRA_TEXT).nonBlank()
                ?: return null
            // `when` is the notification's own time; the unstyled fallback has no other stamp.
            val at = notification.`when`.takeIf { it > 0 } ?: sbn.postTime
            messages += DuetMessage(text, at, false)
            textOnlyStamps = true
        }

        // The platform keeps shade replies newest first.
        val history = extras.getCharSequenceArray(Notification.EXTRA_REMOTE_INPUT_HISTORY)
            ?.mapNotNull { it.nonBlank() }
            ?.reversed()
            .orEmpty()
        val ownerTexts = messages.filter { it.fromOwner }.map { it.text }.toSet()
        for (text in history) {
            if (text in ownerTexts) continue
            messages += DuetMessage(text, sbn.postTime, true)
        }

        val title = style?.conversationTitle.nonBlank()
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE).nonBlank()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE).nonBlank()

        val actions = notification.actions?.filterNotNull().orEmpty()
        val candidate = replyCandidate(actions)
        val answerable = actions.filterNot { isMarkAsRead(it) }
        // Inline reply only on the plain shape: one free-form action plus at most mark-as-read.
        val reply = candidate
            ?.takeIf { answerable.size == 1 && answerable[0] === it }
            ?.let { action ->
                val input = action.remoteInputs.orEmpty().first { it.allowFreeFormInput }
                ReplyTarget(action, input)
            }
        // SEAM(approval): titles only, never fired. Task 7 Step 1 decides whether approvals
        // may be answered from here (see the Plan 5a Task 7 Step 1 note).
        val otherActionTitles = answerable
            .filter { it !== candidate }
            .mapNotNull { it.title.nonBlank() }

        return DuetPost(
            notificationKey = sbn.key,
            sessionId = DuetSessionKey.of(sbn),
            postedAtMillis = sbn.postTime,
            title = title,
            messages = messages,
            otherActionTitles = otherActionTitles,
            reply = reply,
            open = notification.contentIntent,
            textOnlyStamps = textOnlyStamps,
        )
    }

    /** The first action with a free-form RemoteInput, preferring the semantic Reply. */
    private fun replyCandidate(actions: List<Notification.Action>): Notification.Action? {
        val freeForm = actions.filter { action ->
            !isMarkAsRead(action) && action.remoteInputs.orEmpty().any { it.allowFreeFormInput }
        }
        return freeForm.firstOrNull { semantic(it) == NotificationCompat.Action.SEMANTIC_ACTION_REPLY }
            ?: freeForm.firstOrNull()
    }

    private fun isMarkAsRead(action: Notification.Action): Boolean =
        semantic(action) == NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ

    private fun semantic(action: Notification.Action): Int =
        if (Build.VERSION.SDK_INT >= 28) action.semanticAction else NotificationCompat.Action.SEMANTIC_ACTION_NONE

    private fun CharSequence?.nonBlank(): String? = this?.toString()?.takeIf { it.isNotBlank() }
}
