package com.mohabfawzy.agentdroid.ai.voice

import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import com.mohabfawzy.agentdroid.ai.model.AiError
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpeechListenerTest {
    private val events = mutableListOf<SpeechEvent>()
    private val listener: RecognitionListener = speechListener { events += it }

    private fun results(vararg texts: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, ArrayList(texts.toList()))
    }

    @Test
    fun readyEmitsReady() {
        listener.onReadyForSpeech(Bundle())
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Ready), events)
    }

    @Test
    fun partialResultsEmitPartial() {
        listener.onPartialResults(results("hello wor", "hello war"))
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Partial("hello wor")), events)
    }

    @Test
    fun emptyPartialIsDropped() {
        listener.onPartialResults(Bundle())
        listener.onPartialResults(results(""))
        assertEquals(emptyList<SpeechEvent>(), events)
    }

    @Test
    fun resultsEmitFinalBest() {
        listener.onResults(results("hello world", "hello word"))
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("hello world")), events)
    }

    @Test
    fun resultsWithNothingEmitEmptyFinal() {
        listener.onResults(Bundle())
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("")), events)
    }

    @Test
    fun noMatchEmitsEmptyFinal() {
        listener.onError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("")), events)
    }

    @Test
    fun speechTimeoutEmitsEmptyFinal() {
        listener.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("")), events)
    }

    @Test
    fun permissionErrorIsMicPermission() {
        listener.onError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Failed(AiError.MicPermission)), events)
    }

    @Test
    fun languageUnavailableIsPackMissing() {
        listener.onError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        listener.onError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertEquals(
            listOf<SpeechEvent>(
                SpeechEvent.Failed(AiError.SpeechPackMissing),
                SpeechEvent.Failed(AiError.SpeechPackMissing),
            ),
            events,
        )
    }

    @Test
    fun otherErrorsAreSpeechUnavailable() {
        listener.onError(SpeechRecognizer.ERROR_NETWORK)
        listener.onError(SpeechRecognizer.ERROR_AUDIO)
        listener.onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        assertEquals(List(3) { SpeechEvent.Failed(AiError.SpeechUnavailable) }, events)
    }

    @Test
    fun mapSpeechErrorGivesSpeechUnavailableForTheCodesTheListenerHandles() {
        assertEquals(AiError.SpeechUnavailable, mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals(AiError.SpeechUnavailable, mapSpeechError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }
}
