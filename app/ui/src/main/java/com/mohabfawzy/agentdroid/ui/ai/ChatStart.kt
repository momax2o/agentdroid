package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.ai.model.AiError
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Why the chat sheet is opening. It travels as a JSON extra on the intent. */
@Serializable
sealed interface ChatStart {
    @Serializable @SerialName("keyboard") data object Keyboard : ChatStart

    /** [text] is what the owner typed or said. It is never logged. */
    @Serializable @SerialName("send") data class Send(val text: String, val viaVoice: Boolean) : ChatStart
    @Serializable @SerialName("speech_failed") data class SpeechFailed(val error: AiError) : ChatStart
}

/** What the chat does as soon as it opens. */
sealed interface InitialAction {
    data class Send(val text: String, val viaVoice: Boolean) : InitialAction

    /** Put [text] in the field, without sending, and show [banner]. */
    data class Prefill(val text: String, val banner: AiError) : InitialAction
    data class Banner(val error: AiError) : InitialAction
    data object FocusKeyboard : InitialAction
}

fun initialAction(start: ChatStart, hasKey: Boolean): InitialAction = when (start) {
    ChatStart.Keyboard -> if (hasKey) InitialAction.FocusKeyboard else InitialAction.Banner(AiError.NoKey)
    is ChatStart.Send ->
        if (hasKey) InitialAction.Send(start.text, start.viaVoice) else InitialAction.Prefill(start.text, AiError.NoKey)
    is ChatStart.SpeechFailed -> InitialAction.Banner(start.error)
}

private val startJson = Json { ignoreUnknownKeys = true }

fun ChatStart.toJson(): String = startJson.encodeToString(ChatStart.serializer(), this)

/** A start that cannot be read (a stale or damaged extra) opens the keyboard. */
fun chatStartFromJson(json: String?): ChatStart =
    if (json == null) ChatStart.Keyboard
    else try {
        startJson.decodeFromString(ChatStart.serializer(), json)
    } catch (_: Exception) {
        ChatStart.Keyboard
    }
