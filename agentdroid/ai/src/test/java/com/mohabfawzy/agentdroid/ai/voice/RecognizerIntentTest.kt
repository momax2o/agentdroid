package com.mohabfawzy.agentdroid.ai.voice

import android.speech.RecognizerIntent
import com.mohabfawzy.agentdroid.data.SpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecognizerIntentTest {
    @Test
    fun alwaysPrefersOffline() {
        for (language in SpeechLanguage.entries) {
            for (sdk in listOf(31, 33, 34, 36)) {
                val intent = recognizerIntent(language, sdk)
                assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
                assertEquals(
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL),
                )
                assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
                assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
            }
        }
    }

    @Test
    fun englishPinsEnUS() {
        val intent = recognizerIntent(SpeechLanguage.English, 36)
        assertEquals("en-US", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION))
    }

    @Test
    fun arabicPinsArEG() {
        val intent = recognizerIntent(SpeechLanguage.ArabicEgypt, 36)
        assertEquals("ar-EG", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION))
    }

    @Test
    fun autoAddsDetectionOn34() {
        val intent = recognizerIntent(SpeechLanguage.Auto, 34)
        assertEquals("en-US", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, false))
        assertEquals(
            listOf("en-US", "ar-EG"),
            intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES),
        )
        assertEquals(
            RecognizerIntent.LANGUAGE_SWITCH_BALANCED,
            intent.getStringExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH),
        )
    }

    @Test
    fun autoHasNoDetectionBelow34() {
        val intent = recognizerIntent(SpeechLanguage.Auto, 33)
        assertEquals("en-US", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION))
        assertNull(intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES))
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH))
    }
}
