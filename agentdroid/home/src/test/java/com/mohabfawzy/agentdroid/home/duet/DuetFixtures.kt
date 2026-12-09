package com.mohabfawzy.agentdroid.home.duet

import com.mohabfawzy.agentdroid.duet.DuetMessage
import com.mohabfawzy.agentdroid.duet.DuetSession

/** A session built for the UI tests. [messages] are (fromOwner, text, atMillis). */
fun session(
    id: String = "s1",
    title: String? = "Checkout fix",
    messages: List<DuetMessage> = listOf(DuetMessage("Which branch?", 1_000L, fromOwner = false)),
    needsYou: Boolean = true,
    hasNewReply: Boolean = needsYou,
    canReply: Boolean = true,
    otherActionTitles: List<String> = emptyList(),
    lastPostedAtMillis: Long = messages.lastOrNull()?.atMillis ?: 0L,
) = DuetSession(
    id = id,
    title = title,
    messages = messages,
    lastPostedAtMillis = lastPostedAtMillis,
    hasNewReply = hasNewReply,
    needsYou = needsYou,
    canReply = canReply,
    otherActionTitles = otherActionTitles,
)

fun claude(text: String, at: Long) = DuetMessage(text, at, fromOwner = false)
fun owner(text: String, at: Long) = DuetMessage(text, at, fromOwner = true)
