package com.mohabfawzy.agentdroid.duet

import android.app.Notification
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuetParserTest {

    @Test
    fun otherPackagesIgnored() {
        assertNull(DuetParser.parse(duetSbn(pkg = "com.example.chat")))
    }

    @Test
    fun groupSummaryIgnored() {
        assertNull(DuetParser.parse(duetSbn(groupSummary = true)))
    }

    @Test
    fun blankTextIgnored() {
        assertNull(DuetParser.parse(duetSbn(messages = listOf(Triple("Claude", "   ", 10L)))))
        assertNull(DuetParser.parse(duetSbn(styled = false, messages = listOf(Triple("Claude", "", 10L)))))
    }

    @Test
    fun messagingStyleReadsMessagesInOrder() {
        val post = DuetParser.parse(
            duetSbn(messages = listOf(Triple("Claude", "Draft ready", 10L), Triple(null, "ok", 20L)))
        )!!
        assertEquals(
            listOf(DuetMessage("Draft ready", 10, false), DuetMessage("ok", 20, true)),
            post.messages
        )
    }

    @Test
    fun replyTargetFound() {
        val post = DuetParser.parse(duetSbn())!!
        assertEquals("reply_text", post.reply!!.remoteInput.resultKey)
    }

    @Test
    fun otherActionsAreTitlesOnly() {
        val post = DuetParser.parse(duetSbn(otherActions = listOf("Approve", "Deny")))!!
        assertEquals(listOf("Approve", "Deny"), post.otherActionTitles)
    }

    @Test
    fun replyTargetOnlyForASingleFreeFormAction() {
        // F1: any other action next to Reply means no inline reply, only the titles.
        val mixed = DuetParser.parse(duetSbn(otherActions = listOf("Approve", "Deny")))!!
        assertNull(mixed.reply)
        val twoFreeForm = DuetParser.parse(duetSbn(extraFreeFormAction = "Edit"))!!
        assertNull(twoFreeForm.reply)
        // Reply alone, and Reply plus mark-as-read, are plain replies.
        assertNotNull(DuetParser.parse(duetSbn())!!.reply)
        val withRead = DuetParser.parse(duetSbn(markAsRead = true))!!
        assertNotNull(withRead.reply)
        assertEquals(emptyList<String>(), withRead.otherActionTitles)
    }

    @Test
    fun choiceOnlyActionIsAListedTitleAndBlocksReply() {
        // F19: a choices-only RemoteInput is neither the reply target nor lost.
        val post = DuetParser.parse(duetSbn(choiceOnlyAction = "Pick one"))!!
        assertEquals(listOf("Pick one"), post.otherActionTitles)
        assertNull(post.reply)
        val noReply = DuetParser.parse(duetSbn(reply = false, choiceOnlyAction = "Pick one"))!!
        assertEquals(listOf("Pick one"), noReply.otherActionTitles)
    }

    @Test
    fun plainNotificationFallsBackToText() {
        val post = DuetParser.parse(
            duetSbn(styled = false, postTime = 500, messages = listOf(Triple("Claude", "Hi", 0L)))
        )!!
        assertEquals(listOf(DuetMessage("Hi", 500, false)), post.messages)
    }

    @Test
    fun remoteInputHistoryBecomesOwnerMessages() {
        // The platform stores the history newest first.
        val post = DuetParser.parse(
            duetSbn(
                postTime = 900,
                messages = listOf(Triple("Claude", "Draft ready", 10L)),
                history = listOf("second", "first"),
            )
        )!!
        assertEquals(
            listOf(
                DuetMessage("Draft ready", 10, false),
                DuetMessage("first", 900, true),
                DuetMessage("second", 900, true),
            ),
            post.messages
        )
    }

    @Test
    fun historyAlreadyInStyleIsNotDuplicated() {
        val post = DuetParser.parse(
            duetSbn(
                postTime = 900,
                messages = listOf(Triple("Claude", "Draft ready", 10L), Triple(null, "ok", 20L)),
                history = listOf("ok", "later"),
            )
        )!!
        assertEquals(
            listOf(
                DuetMessage("Draft ready", 10, false),
                DuetMessage("ok", 20, true),
                DuetMessage("later", 900, true),
            ),
            post.messages
        )
    }

    @Test
    fun sessionKeyPrefersShortcutId() {
        val hint = Bundle().apply { putString(DuetSessionKey.HINT_PREFIX + "SESSION_KEY", "s-1") }
        val withHint = duetSbn(id = 1, shortcutId = "sc-1", extras = hint)
        val withoutHint = duetSbn(id = 2, shortcutId = "sc-1")
        assertEquals(DuetSessionKey.of(withHint), DuetSessionKey.of(withoutHint))
        assertNotEquals(DuetSessionKey.of(withHint), DuetSessionKey.of(duetSbn(id = 3, extras = hint)))
        assertFalse(DuetSessionKey.of(withHint).contains("sc-1"))
    }

    @Test
    fun sessionKeyUsesInternalHintWhenNoShortcut() {
        fun hinted(id: Int, value: String) = duetSbn(
            id = id,
            extras = Bundle().apply { putString(DuetSessionKey.HINT_PREFIX + "SESSION_KEY", value) },
        )
        assertEquals(DuetSessionKey.of(hinted(1, "s-1")), DuetSessionKey.of(hinted(2, "s-1")))
        assertNotEquals(DuetSessionKey.of(hinted(1, "s-1")), DuetSessionKey.of(hinted(1, "s-2")))
        assertNotEquals(DuetSessionKey.of(hinted(1, "s-1")), DuetSessionKey.of(duetSbn(id = 1)))
        // F16: the raw value never becomes the id.
        assertFalse(DuetSessionKey.of(hinted(1, "s-1")).contains("s-1"))
    }

    @Test
    fun sessionKeyFallsBackToNotificationKey() {
        val plain = duetSbn(id = 1)
        assertEquals(DuetSessionKey.of(plain), DuetSessionKey.of(duetSbn(id = 1)))
        assertNotEquals(DuetSessionKey.of(plain), DuetSessionKey.of(duetSbn(id = 2)))
        val intHint = duetSbn(
            id = 1,
            extras = Bundle().apply { putInt(DuetSessionKey.HINT_PREFIX + "SESSION_KEY", 7) },
        )
        assertEquals(DuetSessionKey.of(plain), DuetSessionKey.of(intHint))
        val blankHint = duetSbn(
            id = 1,
            extras = Bundle().apply { putString(DuetSessionKey.HINT_PREFIX + "SESSION_KEY", "  ") },
        )
        assertEquals(DuetSessionKey.of(plain), DuetSessionKey.of(blankHint))
        assertFalse(DuetSessionKey.of(plain).contains(plain.key))
    }

    @Test
    fun unrelatedInternalExtrasAreIgnored() {
        val plain = duetSbn(id = 1)
        val other = duetSbn(
            id = 1,
            extras = Bundle().apply { putString(DuetSessionKey.HINT_PREFIX + "ACCOUNT_ID", "acc-1") },
        )
        assertEquals(DuetSessionKey.of(plain), DuetSessionKey.of(other))
    }

    @Test
    fun severalMatchingHintsAreTakenInSortedOrder() {
        val both = duetSbn(
            id = 1,
            extras = Bundle().apply {
                putString(DuetSessionKey.HINT_PREFIX + "SESSION_B", "b")
                putString(DuetSessionKey.HINT_PREFIX + "SESSION_A", "a")
            },
        )
        val onlyA = duetSbn(
            id = 2,
            extras = Bundle().apply { putString(DuetSessionKey.HINT_PREFIX + "SESSION_A", "a") },
        )
        assertEquals(DuetSessionKey.of(both), DuetSessionKey.of(onlyA))
    }

    @Test
    fun contentIntentKept() {
        val intent = contentIntent()
        val post = DuetParser.parse(duetSbn(contentIntent = intent))!!
        assertSame(intent, post.open)
    }

    @Test
    fun titleComesFromConversationTitleThenExtras() {
        val styled = duetSbn(conversationTitle = "Repo fix")
        assertEquals("Repo fix", DuetParser.parse(styled)!!.title)
        val plain = duetSbn(
            styled = false,
            extras = Bundle().apply { putCharSequence(Notification.EXTRA_TITLE, "Plain title") },
        )
        assertEquals("Plain title", DuetParser.parse(plain)!!.title)
        val blank = duetSbn(
            styled = false,
            extras = Bundle().apply { putCharSequence(Notification.EXTRA_TITLE, "  ") },
        )
        assertNull(DuetParser.parse(blank)!!.title)
    }

    @Test
    fun malformedExtrasParseToNull() {
        // F8: reading another app's extras can throw; the parser must swallow it.
        val sbn = duetSbn()
        @Suppress("UsePropertyAccessSyntax")
        sbn.notification.extras = null
        assertNull(DuetParser.parse(sbn))
    }

    @Test
    fun toStringCarriesNoMessageText() {
        // F8: a crash report that prints these must not contain Duet text or keys.
        val sbn = duetSbn(
            messages = listOf(Triple("Claude", "TOPSECRET reply", 10L)),
            otherActions = listOf("ApproveSECRET"),
            extras = Bundle().apply { putCharSequence(Notification.EXTRA_TITLE, "TITLESECRET") },
        )
        val post = DuetParser.parse(sbn)!!
        val session = buildSessions(listOf(post), emptyMap()).single()
        val all = listOf(
            post.messages.first().toString(),
            post.toString(),
            session.toString(),
            DuetState(true, listOf(session)).toString(),
            post.reply.toString(),
        ).joinToString("\n")
        assertFalse(all.contains("SECRET"))
        assertFalse(all.contains(post.notificationKey))
        assertFalse(all.contains(post.sessionId))
        assertTrue(post.toString().isNotBlank())
    }
}
