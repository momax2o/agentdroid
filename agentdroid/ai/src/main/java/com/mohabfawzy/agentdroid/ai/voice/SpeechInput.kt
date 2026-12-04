package com.mohabfawzy.agentdroid.ai.voice

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.data.SpeechLanguage

/**
 * What the recognizer reports while it listens. Nothing here is ever logged: the
 * recognized text is the user's voice.
 */
sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data class Partial(val text: String) : SpeechEvent

    /** [text] is "" when nothing was heard. */
    data class Final(val text: String) : SpeechEvent
    data class Failed(val error: AiError) : SpeechEvent
}

enum class SpeechAvailability { Ready, NoOnDeviceRecognizer, NoPermission }

/** Speech to text, on the device only. Held by nothing between uses. */
interface SpeechInput {
    fun availability(): SpeechAvailability

    /** Main thread. Events arrive on the main thread until a [SpeechEvent.Final] or [SpeechEvent.Failed]. */
    fun start(language: SpeechLanguage, onEvent: (SpeechEvent) -> Unit)

    /** Ask for the final result of what has been heard so far. */
    fun stop()

    /** Drop the session without a result. No further events are delivered. */
    fun cancel()

    /** API 33+: ask the system to fetch the on-device pack for [language]. Below that: a no-op. */
    fun downloadLanguage(language: SpeechLanguage)
}

private const val ENGLISH_TAG = "en-US"
private const val ARABIC_EGYPT_TAG = "ar-EG"

/**
 * Turns the platform callbacks into [SpeechEvent]s. A final result with no text and the
 * two "heard nothing" errors ([SpeechRecognizer.ERROR_NO_MATCH],
 * [SpeechRecognizer.ERROR_SPEECH_TIMEOUT]) all become `Final("")`; every other error goes
 * through [mapSpeechError].
 */
fun speechListener(onEvent: (SpeechEvent) -> Unit): RecognitionListener = object : RecognitionListener {
    override fun onReadyForSpeech(params: Bundle?) = onEvent(SpeechEvent.Ready)

    override fun onPartialResults(partialResults: Bundle?) {
        val text = bestResult(partialResults)
        if (text.isNotEmpty()) onEvent(SpeechEvent.Partial(text))
    }

    override fun onResults(results: Bundle?) = onEvent(SpeechEvent.Final(bestResult(results)))

    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                onEvent(SpeechEvent.Final(""))
            else -> onEvent(SpeechEvent.Failed(mapSpeechError(error)))
        }
    }

    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}

private fun bestResult(bundle: Bundle?): String =
    bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

/**
 * The intent for one listening session. It always prefers offline recognition. [sdkInt] is
 * a parameter so the API 34 language detection extras can be tested.
 */
@SuppressLint("InlinedApi", "NewApi")
fun recognizerIntent(language: SpeechLanguage, sdkInt: Int): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(
            RecognizerIntent.EXTRA_LANGUAGE,
            if (language == SpeechLanguage.ArabicEgypt) ARABIC_EGYPT_TAG else ENGLISH_TAG,
        )
        if (language == SpeechLanguage.Auto && sdkInt >= 34) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putStringArrayListExtra(
                RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                arrayListOf(ENGLISH_TAG, ARABIC_EGYPT_TAG),
            )
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
        }
    }

/**
 * The error for a recognizer error code. [SpeechRecognizer.ERROR_NO_MATCH] and
 * [SpeechRecognizer.ERROR_SPEECH_TIMEOUT] are not errors for the user ([speechListener]
 * turns them into `Final("")`); if one reaches here anyway it is [AiError.SpeechUnavailable].
 */
@SuppressLint("InlinedApi", "NewApi")
fun mapSpeechError(code: Int): AiError = when (code) {
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> AiError.MicPermission
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> AiError.SpeechPackMissing
    else -> AiError.SpeechUnavailable
}
