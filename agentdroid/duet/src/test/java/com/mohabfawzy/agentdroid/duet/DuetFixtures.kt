package com.mohabfawzy.agentdroid.duet

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider

private fun context(): Context = ApplicationProvider.getApplicationContext()

/**
 * A Duet-shaped notification. [messages] are (sender, text, time); a null sender is the owner.
 * Actions are added in this order: [otherActions], an optional mark-as-read, the choice-only
 * and extra free-form actions, then the Reply action (last, as Duet posts it).
 */
fun duetSbn(
    id: Int = 1,
    postTime: Long = 1_000,
    messages: List<Triple<String?, String, Long>> = listOf(Triple("Claude", "hello", 1_000L)),
    reply: Boolean = true,
    otherActions: List<String> = emptyList(),
    shortcutId: String? = null,
    extras: Bundle = Bundle(),
    groupSummary: Boolean = false,
    history: List<String> = emptyList(),
    pkg: String = DUET_PACKAGE,
    styled: Boolean = true,
    contentIntent: PendingIntent? = null,
    markAsRead: Boolean = false,
    choiceOnlyAction: String? = null,
    extraFreeFormAction: String? = null,
    conversationTitle: String? = null,
): StatusBarNotification {
    val ctx = context()
    val builder = NotificationCompat.Builder(ctx, "bogosort")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setWhen(postTime)
    if (styled) {
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
        for ((sender, text, time) in messages) {
            val person = sender?.let { Person.Builder().setName(it).build() }
            style.addMessage(text, time, person)
        }
        if (conversationTitle != null) style.conversationTitle = conversationTitle
        builder.setStyle(style)
    } else {
        builder.setContentText(messages.lastOrNull()?.second)
    }
    for (title in otherActions) {
        builder.addAction(0, title, broadcast(ctx, "other-$title", mutable = false))
    }
    if (markAsRead) {
        builder.addAction(
            NotificationCompat.Action.Builder(0, "Mark as read", broadcast(ctx, "read", false))
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                .build()
        )
    }
    if (choiceOnlyAction != null) {
        builder.addAction(
            NotificationCompat.Action.Builder(0, choiceOnlyAction, broadcast(ctx, "choice", true))
                .addRemoteInput(
                    RemoteInput.Builder("choice_text")
                        .setAllowFreeFormInput(false)
                        .setChoices(arrayOf("A", "B"))
                        .build()
                )
                .build()
        )
    }
    if (extraFreeFormAction != null) {
        builder.addAction(
            NotificationCompat.Action.Builder(0, extraFreeFormAction, broadcast(ctx, "extra", true))
                .addRemoteInput(RemoteInput.Builder("extra_text").build())
                .build()
        )
    }
    if (reply) {
        builder.addAction(
            NotificationCompat.Action.Builder(0, "Reply", broadcast(ctx, "reply", true))
                .addRemoteInput(RemoteInput.Builder("reply_text").build())
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .build()
        )
    }
    if (history.isNotEmpty()) builder.setRemoteInputHistory(history.toTypedArray())
    if (shortcutId != null) builder.setShortcutId(shortcutId)
    if (groupSummary) builder.setGroup("duet").setGroupSummary(true)
    if (contentIntent != null) builder.setContentIntent(contentIntent)
    builder.addExtras(extras)
    return StatusBarNotification(
        pkg, pkg, id, null, 0, 0, 0, builder.build(), Process.myUserHandle(), postTime
    )
}

private fun broadcast(ctx: Context, action: String, mutable: Boolean): PendingIntent =
    PendingIntent.getBroadcast(
        ctx, 0, Intent(action).setPackage(ctx.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
    )

fun contentIntent(): PendingIntent = broadcast(context(), "open", false)
