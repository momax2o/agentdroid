package com.mohabfawzy.agentdroid.duet

/**
 * The Claude message the owner last answered in a session, kept by identity, not by clock:
 * Duet's stamps and the phone's clock are unrelated. [textOnly] is set when the message came
 * from the unstyled fallback, whose stamp moves on every repost.
 */
internal data class AnsweredMessage(val text: String, val atMillis: Long, val textOnly: Boolean) {
    override fun toString(): String = "AnsweredMessage"

    fun matches(message: DuetMessage): Boolean =
        text == message.text && (textOnly || atMillis == message.atMillis)
}

/** Sessions, newest first. A session is the union of its notifications' messages. */
internal fun buildSessions(
    posts: Collection<DuetPost>,
    answered: Map<String, AnsweredMessage>,
): List<DuetSession> =
    posts.groupBy { it.sessionId }.map { (id, group) ->
        val newest = group.maxByOrNull { it.postedAtMillis }!!
        val messages = group.flatMap { it.messages }.distinct().sortedBy { it.atMillis }
        val last = messages.last()
        val hasNewReply = !last.fromOwner && answered[id]?.matches(last) != true
        val isQuestion = last.text.trimEnd().let { it.endsWith("?") || it.endsWith("\u061F") }
        val hasApproval = newest.otherActionTitles.isNotEmpty()
        DuetSession(
            id = id,
            title = newest.title,
            messages = messages,
            lastPostedAtMillis = newest.postedAtMillis,
            hasNewReply = hasNewReply,
            needsYou = hasNewReply && (hasApproval || isQuestion),
            canReply = group.any { it.reply != null },
            otherActionTitles = newest.otherActionTitles,
        )
    }.sortedByDescending { it.lastPostedAtMillis }

/** The last Claude message of a session's posts, with the stamp mode of its newest post. */
internal fun lastClaudeMessage(posts: Collection<DuetPost>): AnsweredMessage? {
    if (posts.isEmpty()) return null
    val newest = posts.maxByOrNull { it.postedAtMillis }!!
    val last = posts.flatMap { it.messages }.distinct().sortedBy { it.atMillis }
        .lastOrNull { !it.fromOwner } ?: return null
    return AnsweredMessage(last.text, last.atMillis, newest.textOnlyStamps)
}
