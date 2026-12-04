package com.mohabfawzy.agentdroid.ai.voice

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.data.SpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
class AndroidSpeechInputTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val created = mutableListOf<SpeechRecognizer>()
    private val factory: (Context) -> SpeechRecognizer = { ctx ->
        SpeechRecognizer.createSpeechRecognizer(ctx).also { created += it }
    }
    private val events = mutableListOf<SpeechEvent>()

    @Before
    fun setUp() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    private fun input(sdkInt: Int = 36) = AndroidSpeechInput(app, factory, sdkInt)

    private fun shadow(index: Int = created.lastIndex) = shadowOf(created[index])

    private fun results(text: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
    }

    @Test
    fun belowApi31IsNoOnDeviceRecognizer() {
        assertEquals(SpeechAvailability.NoOnDeviceRecognizer, input(sdkInt = 30).availability())
    }

    @Test
    fun noOnDeviceRecognizerWhenNoneInstalled() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        assertEquals(SpeechAvailability.NoOnDeviceRecognizer, input().availability())
    }

    @Test
    fun noPermissionWithoutRecordAudio() {
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        assertEquals(SpeechAvailability.NoPermission, input().availability())
    }

    @Test
    fun readyWhenRecognizerAndPermissionArePresent() {
        assertEquals(SpeechAvailability.Ready, input().availability())
    }

    @Test
    fun nothingCreatedUntilStart() {
        val speech = input()
        speech.availability()
        speech.stop()
        speech.cancel()
        assertEquals(0, created.size)
        speech.start(SpeechLanguage.English) { events += it }
        assertEquals(1, created.size)
    }

    @Test
    fun startSendsTheRecognizerIntentAndForwardsEvents() {
        val speech = input()
        speech.start(SpeechLanguage.ArabicEgypt) { events += it }
        val intent = shadow().lastRecognizerIntent
        assertEquals("ar-EG", intent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
        shadow().triggerOnReadyForSpeech(Bundle())
        shadow().triggerOnPartialResults(results("hel"))
        assertEquals(listOf(SpeechEvent.Ready, SpeechEvent.Partial("hel")), events)
        assertFalse(shadow().isDestroyed)
    }

    @Test
    fun finalDestroysTheRecognizer() {
        val speech = input()
        speech.start(SpeechLanguage.English) { events += it }
        shadow().triggerOnResults(results("hello"))
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("hello")), events)
        assertTrue(shadow().isDestroyed)
    }

    @Test
    fun emptyFinalOnNoMatchAlsoDestroys() {
        val speech = input()
        speech.start(SpeechLanguage.English) { events += it }
        shadow().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("")), events)
        assertTrue(shadow().isDestroyed)
    }

    @Test
    fun failedDestroysTheRecognizer() {
        val speech = input()
        speech.start(SpeechLanguage.English) { events += it }
        shadow().triggerOnError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Failed(AiError.MicPermission)), events)
        assertTrue(shadow().isDestroyed)
    }

    @Test
    fun cancelDestroysAndDropsLateEvents() {
        val speech = input()
        speech.start(SpeechLanguage.English) { events += it }
        speech.cancel()
        assertTrue(shadow().isDestroyed)
        shadow().triggerOnResults(results("too late"))
        shadow().triggerOnError(SpeechRecognizer.ERROR_NETWORK)
        assertEquals(emptyList<SpeechEvent>(), events)
    }

    @Test
    fun startWhileAliveCancelsTheOldRecognizerFirst() {
        val speech = input()
        val first = mutableListOf<SpeechEvent>()
        speech.start(SpeechLanguage.English) { first += it }
        speech.start(SpeechLanguage.English) { events += it }
        assertEquals(2, created.size)
        assertTrue(shadow(0).isDestroyed)
        assertFalse(shadow(1).isDestroyed)
        shadow(0).triggerOnResults(results("stale"))
        shadow(1).triggerOnResults(results("fresh"))
        assertEquals(emptyList<SpeechEvent>(), first)
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Final("fresh")), events)
    }

    @Test
    fun aRecognizerThatCannotBeCreatedFailsAsUnavailable() {
        val speech = AndroidSpeechInput(app, { throw IllegalStateException("no service") }, 36)
        speech.start(SpeechLanguage.English) { events += it }
        assertEquals(listOf<SpeechEvent>(SpeechEvent.Failed(AiError.SpeechUnavailable)), events)
    }

    @Test
    fun downloadLanguageIsANoOpBelowApi33() {
        input(sdkInt = 32).downloadLanguage(SpeechLanguage.ArabicEgypt)
        assertEquals(0, created.size)
    }

    @Test
    fun downloadLanguageAsksTheRecognizerOnApi33() {
        input(sdkInt = 33).downloadLanguage(SpeechLanguage.ArabicEgypt)
        assertEquals(1, created.size)
        val intent = shadow().latestModelDownloadIntent!!
        assertEquals("ar-EG", intent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
    }
}
