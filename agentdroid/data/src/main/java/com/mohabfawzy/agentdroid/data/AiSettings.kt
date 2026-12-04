package com.mohabfawzy.agentdroid.data

import kotlinx.serialization.Serializable

/** How the owner talks to Claude: the orb's hold gesture, or the Wispr Flow keyboard. */
@Serializable
enum class VoiceInput { OnDevice, WisprFlow }

@Serializable
enum class SpeechLanguage { Auto, English, ArabicEgypt }

/**
 * The owner's Claude choices. The API key is not here: it lives encrypted in its
 * own file, never in this one.
 */
@Serializable
data class AiSettings(
    val model: String = "claude-opus-5-5",
    val voiceInput: VoiceInput = VoiceInput.OnDevice,
    val speechLanguage: SpeechLanguage = SpeechLanguage.Auto,
    val speakAnswers: Boolean = true,
)
