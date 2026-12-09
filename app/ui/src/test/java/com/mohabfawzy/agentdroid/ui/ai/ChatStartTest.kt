package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.ai.model.AiError
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatStartTest {
    @Test
    fun keyboardWithKeyFocuses() {
        assertEquals(InitialAction.FocusKeyboard, initialAction(ChatStart.Keyboard, hasKey = true))
    }

    @Test
    fun keyboardWithoutKeyShowsNoKeyBanner() {
        assertEquals(InitialAction.Banner(AiError.NoKey), initialAction(ChatStart.Keyboard, hasKey = false))
    }

    @Test
    fun sendWithKeySends() {
        assertEquals(
            InitialAction.Send("hi", true),
            initialAction(ChatStart.Send("hi", true), hasKey = true),
        )
    }

    @Test
    fun sendWithoutKeyPrefillsWithNoKeyBanner() {
        assertEquals(
            InitialAction.Prefill("hi", AiError.NoKey),
            initialAction(ChatStart.Send("hi", false), hasKey = false),
        )
    }

    @Test
    fun speechFailedShowsBanner() {
        val start = ChatStart.SpeechFailed(AiError.MicPermission)
        assertEquals(InitialAction.Banner(AiError.MicPermission), initialAction(start, hasKey = true))
        assertEquals(InitialAction.Banner(AiError.MicPermission), initialAction(start, hasKey = false))
    }

    @Test
    fun chatStartRoundTripsThroughJson() {
        listOf(
            ChatStart.Keyboard,
            ChatStart.Send("set an alarm for 7", true),
            ChatStart.SpeechFailed(AiError.SpeechNotUnderstood),
            ChatStart.SpeechFailed(AiError.RateLimited(12)),
        ).forEach { assertEquals(it, chatStartFromJson(it.toJson())) }
    }

    @Test
    fun anUnreadableStartOpensTheKeyboard() {
        assertEquals(ChatStart.Keyboard, chatStartFromJson(null))
        assertEquals(ChatStart.Keyboard, chatStartFromJson("{not json"))
    }
}
