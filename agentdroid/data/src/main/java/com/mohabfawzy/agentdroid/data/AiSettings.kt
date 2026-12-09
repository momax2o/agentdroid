package com.mohabfawzy.agentdroid.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** How the owner talks to Claude: the orb's hold gesture, or the Wispr Flow keyboard. */
@Serializable
enum class VoiceInput { OnDevice, WisprFlow }

/**
 * The old "Ask Claude with" choice. Only read, to carry an old settings file over to [AskTarget];
 * nothing writes it any more.
 */
@Serializable
enum class ClaudeBackend { Api, ClaudeApp }

/**
 * Where the orb sends what the owner says or types: Agentdroid's own chat (API key), or an app on the
 * phone that takes shared text. [packageName] is null for Agentdroid itself.
 */
@Serializable
enum class AskTarget(val packageName: String?) {
    Agentdroid(null),
    ClaudeApp("com.anthropic.claude"),
    ChatGpt("com.openai.chatgpt"),
    MausBot("com.openmausbot.companion"),
}

@Serializable
enum class SpeechLanguage { Auto, English, ArabicEgypt }

/**
 * The owner's Claude choices. The API key is not here: it lives encrypted in its
 * own file, never in this one. A file from before [defaultTarget] existed still reads:
 * its `backend` becomes the default (see [AiSettingsSerializer]).
 */
@Serializable(with = AiSettingsSerializer::class)
data class AiSettings(
    val model: String = "claude-opus-5-5",
    val voiceInput: VoiceInput = VoiceInput.OnDevice,
    val speechLanguage: SpeechLanguage = SpeechLanguage.Auto,
    val speakAnswers: Boolean = true,
    val defaultTarget: AskTarget = AskTarget.Agentdroid,
)

/** The file shape: [AiSettings] plus the old `backend`, which is read once and then dropped. */
@Serializable
private class AiSettingsFile(
    val model: String = "claude-opus-5-5",
    val voiceInput: VoiceInput = VoiceInput.OnDevice,
    val speechLanguage: SpeechLanguage = SpeechLanguage.Auto,
    val speakAnswers: Boolean = true,
    val defaultTarget: AskTarget? = null,
    val backend: ClaudeBackend? = null,
)

internal object AiSettingsSerializer : KSerializer<AiSettings> {
    private val file = AiSettingsFile.serializer()
    override val descriptor: SerialDescriptor = file.descriptor

    override fun deserialize(decoder: Decoder): AiSettings {
        val f = decoder.decodeSerializableValue(file)
        val target = f.defaultTarget
            ?: if (f.backend == ClaudeBackend.ClaudeApp) AskTarget.ClaudeApp else AskTarget.Agentdroid
        return AiSettings(f.model, f.voiceInput, f.speechLanguage, f.speakAnswers, target)
    }

    override fun serialize(encoder: Encoder, value: AiSettings) {
        encoder.encodeSerializableValue(
            file,
            AiSettingsFile(value.model, value.voiceInput, value.speechLanguage, value.speakAnswers, value.defaultTarget),
        )
    }
}
