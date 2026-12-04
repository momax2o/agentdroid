package com.mohabfawzy.agentdroid.ai.model

import androidx.annotation.StringRes
import com.mohabfawzy.agentdroid.ai.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Everything that can go wrong with a Claude turn or a voice turn. No case carries
 * text from an exception or from the API's body that could hold the key: [detail]
 * values are fixed codes.
 */
@Serializable
sealed interface AiError {
    @Serializable @SerialName("no_key") data object NoKey : AiError

    /** A key is stored but cannot be read right now (for example the device is locked). The key is kept. */
    @Serializable @SerialName("key_locked") data object KeyLocked : AiError
    @Serializable @SerialName("invalid_key") data object InvalidKey : AiError
    @Serializable @SerialName("billing") data object Billing : AiError
    @Serializable @SerialName("permission") data class Permission(val detail: String?) : AiError
    @Serializable @SerialName("bad_request") data class BadRequest(val detail: String?) : AiError

    /** [retryAfterSeconds] is null when the API gave none (a spend cap has no countdown). */
    @Serializable @SerialName("rate_limited") data class RateLimited(val retryAfterSeconds: Int?) : AiError
    @Serializable @SerialName("provider_down") data object ProviderDown : AiError
    @Serializable @SerialName("offline") data object Offline : AiError
    @Serializable @SerialName("refused") data object Refused : AiError
    @Serializable @SerialName("cut_short") data object CutShort : AiError
    @Serializable @SerialName("speech_not_understood") data object SpeechNotUnderstood : AiError
    @Serializable @SerialName("mic_permission") data object MicPermission : AiError
    @Serializable @SerialName("speech_pack_missing") data object SpeechPackMissing : AiError
    @Serializable @SerialName("speech_unavailable") data object SpeechUnavailable : AiError
}

enum class AiAction { Retry, OpenSettings, TypeInstead, TryAgain, Allow, Download, NewChat }

/** A string resource and its format arguments, so a message can carry a number. */
data class UiMessage(@StringRes val res: Int, val args: List<Any> = emptyList())

fun AiError.messageRes(): UiMessage = when (this) {
    AiError.NoKey -> UiMessage(R.string.ai_error_no_key)
    AiError.KeyLocked -> UiMessage(R.string.ai_error_key_locked)
    AiError.InvalidKey -> UiMessage(R.string.ai_error_invalid_key)
    AiError.Billing -> UiMessage(R.string.ai_error_billing)
    is AiError.Permission -> UiMessage(R.string.ai_error_permission)
    is AiError.BadRequest -> UiMessage(R.string.ai_error_bad_request)
    is AiError.RateLimited ->
        if (retryAfterSeconds != null) UiMessage(R.string.ai_error_rate_limited, listOf(retryAfterSeconds))
        else UiMessage(R.string.ai_error_rate_limited_plain)
    AiError.ProviderDown -> UiMessage(R.string.ai_error_provider_down)
    AiError.Offline -> UiMessage(R.string.ai_error_offline)
    AiError.Refused -> UiMessage(R.string.ai_error_refused)
    AiError.CutShort -> UiMessage(R.string.ai_error_cut_short)
    AiError.SpeechNotUnderstood -> UiMessage(R.string.ai_error_speech_not_understood)
    AiError.MicPermission -> UiMessage(R.string.ai_error_mic_permission)
    AiError.SpeechPackMissing -> UiMessage(R.string.ai_error_speech_pack)
    AiError.SpeechUnavailable -> UiMessage(R.string.ai_error_speech_unavailable)
}

fun AiError.actions(): List<AiAction> = when (this) {
    AiError.NoKey, AiError.InvalidKey, is AiError.Permission -> listOf(AiAction.OpenSettings)
    AiError.Billing -> listOf(AiAction.OpenSettings, AiAction.Retry)
    is AiError.BadRequest -> listOf(AiAction.NewChat)
    is AiError.RateLimited, AiError.ProviderDown, AiError.Offline, AiError.CutShort, AiError.KeyLocked -> listOf(AiAction.Retry)
    AiError.Refused, AiError.SpeechUnavailable -> listOf(AiAction.TypeInstead)
    AiError.SpeechNotUnderstood -> listOf(AiAction.TryAgain, AiAction.TypeInstead)
    AiError.MicPermission -> listOf(AiAction.Allow, AiAction.TypeInstead)
    AiError.SpeechPackMissing -> listOf(AiAction.Download, AiAction.TypeInstead)
}
