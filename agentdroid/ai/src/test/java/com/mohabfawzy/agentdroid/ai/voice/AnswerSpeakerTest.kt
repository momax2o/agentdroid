package com.mohabfawzy.agentdroid.ai.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnswerSpeakerTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** A TTS engine that records instead of talking. */
    private class FakeTts(context: Context, val onInit: TextToSpeech.OnInitListener) :
        TextToSpeech(context, onInit) {
        var languageResult = LANG_AVAILABLE
        val languages = mutableListOf<Locale>()
        val spoken = mutableListOf<Triple<String, Int, String?>>()
        var stops = 0
        var shutdowns = 0

        override fun setLanguage(loc: Locale?): Int {
            languages += loc!!
            return languageResult
        }

        override fun speak(text: CharSequence?, queueMode: Int, params: Bundle?, utteranceId: String?): Int {
            spoken += Triple(text.toString(), queueMode, utteranceId)
            return SUCCESS
        }

        override fun stop(): Int {
            stops++
            return SUCCESS
        }

        override fun shutdown() {
            shutdowns++
        }
    }

    private class Factory {
        val engines = mutableListOf<FakeTts>()
        val create: (Context, TextToSpeech.OnInitListener) -> TextToSpeech = { ctx, listener ->
            FakeTts(ctx, listener).also { engines += it }
        }
    }

    @Test
    fun ttsNotCreatedUntilSpeak() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        assertEquals(0, factory.engines.size)
        speaker.stop()
        speaker.shutdown()
        assertEquals(0, factory.engines.size)
        speaker.speak("hello")
        assertEquals(1, factory.engines.size)
    }

    @Test
    fun speakableTextStripsMarkdown() {
        assertEquals(
            "Heading bold code and a link now",
            speakableText("# Heading\n**bold** `code` and a_link\n\nhttps://example.com/x?y=1 now"),
        )
        assertEquals("one two three", speakableText("  one \t two\n\n three  "))
    }

    @Test
    fun arabicTextGetsArabicLocale() {
        assertEquals(Locale.forLanguageTag("ar-EG"), speechLocale("مرحبا hello"))
    }

    @Test
    fun latinTextGetsDefaultLocale() {
        assertEquals(Locale.getDefault(), speechLocale("Hello there"))
    }

    @Test
    fun speaksAfterInitWithTheTextsLocale() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("مرحبا")
        val engine = factory.engines.single()
        assertTrue(engine.spoken.isEmpty()) // not yet initialised
        engine.onInit.onInit(TextToSpeech.SUCCESS)
        assertEquals(listOf(Locale.forLanguageTag("ar-EG")), engine.languages)
        assertEquals(listOf("مرحبا"), engine.spoken.map { it.first })
        assertEquals(TextToSpeech.QUEUE_FLUSH, engine.spoken.single().second)
    }

    @Test
    fun speakingTwiceBeforeInitKeepsOnlyTheLatest() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("first")
        speaker.speak("second")
        assertEquals(1, factory.engines.size)
        factory.engines.single().onInit.onInit(TextToSpeech.SUCCESS)
        assertEquals(listOf("second"), factory.engines.single().spoken.map { it.first })
    }

    @Test
    fun speakAfterInitReusesTheEngine() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("one")
        factory.engines.single().onInit.onInit(TextToSpeech.SUCCESS)
        speaker.speak("two")
        assertEquals(1, factory.engines.size)
        assertEquals(listOf("one", "two"), factory.engines.single().spoken.map { it.first })
    }

    @Test
    fun missingLanguageDataDoesNotSpeak() {
        for (result in listOf(TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED)) {
            val factory = Factory()
            val speaker = AnswerSpeaker(context, factory.create)
            speaker.speak("hello")
            factory.engines.single().apply {
                languageResult = result
                onInit.onInit(TextToSpeech.SUCCESS)
                assertTrue(spoken.isEmpty())
            }
        }
    }

    @Test
    fun failedInitDropsTheTextAndReleasesTheEngine() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("hello")
        val first = factory.engines.single()
        first.onInit.onInit(TextToSpeech.ERROR)
        assertTrue(first.spoken.isEmpty())
        assertEquals(1, first.shutdowns)
        // A later speak starts over with a fresh engine.
        speaker.speak("again")
        assertEquals(2, factory.engines.size)
    }

    @Test
    fun initThatFiresInsideTheFactoryIsHandled() {
        val engines = mutableListOf<FakeTts>()
        val speaker = AnswerSpeaker(context) { ctx, listener ->
            FakeTts(ctx, listener).also {
                engines += it
                listener.onInit(TextToSpeech.SUCCESS)
            }
        }
        speaker.speak("hello")
        assertEquals(listOf("hello"), engines.single().spoken.map { it.first })
    }

    @Test
    fun stopFlushesAndDropsAPendingText() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("hello")
        speaker.stop() // before init: nothing to flush yet, but the text must not play later
        factory.engines.single().onInit.onInit(TextToSpeech.SUCCESS)
        assertTrue(factory.engines.single().spoken.isEmpty())

        speaker.speak("again")
        speaker.stop()
        assertEquals(1, factory.engines.single().stops)
    }

    @Test
    fun shutdownReleasesAndALaterSpeakRecreates() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("hello")
        val first = factory.engines.single()
        first.onInit.onInit(TextToSpeech.SUCCESS)
        speaker.shutdown()
        assertEquals(1, first.shutdowns)
        speaker.speak("again")
        assertEquals(2, factory.engines.size)
    }

    @Test
    fun lateInitAfterShutdownSpeaksNothingAndReleasesTheEngine() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("hello")
        val first = factory.engines.single()
        speaker.shutdown()
        first.onInit.onInit(TextToSpeech.SUCCESS)
        assertTrue(first.spoken.isEmpty())
        assertTrue(first.shutdowns >= 1)
    }

    @Test
    fun longTextIsChunkedWithinTheLimit() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        val word = "word "
        val text = word.repeat(TextToSpeech.getMaxSpeechInputLength() / word.length * 2 + 10).trim()
        speaker.speak(text)
        val engine = factory.engines.single()
        engine.onInit.onInit(TextToSpeech.SUCCESS)
        assertTrue(engine.spoken.size >= 3)
        assertTrue(engine.spoken.all { it.first.length <= TextToSpeech.getMaxSpeechInputLength() })
        assertEquals(TextToSpeech.QUEUE_FLUSH, engine.spoken.first().second)
        assertTrue(engine.spoken.drop(1).all { it.second == TextToSpeech.QUEUE_ADD })
        assertEquals(text, engine.spoken.joinToString(" ") { it.first })
    }

    @Test
    fun chunkingPrefersWhitespaceAndHardCutsLongWords() {
        assertEquals(listOf("aaa bbb", "ccc"), chunkForSpeech("aaa bbb ccc", 8))
        assertEquals(listOf("aaaa", "aaaa", "aa"), chunkForSpeech("aaaaaaaaaa", 4))
        assertFalse(chunkForSpeech("short", 100).isEmpty())
    }

    @Test
    fun textThatStripsToNothingIsNotSpoken() {
        val factory = Factory()
        val speaker = AnswerSpeaker(context, factory.create)
        speaker.speak("**  ``  ")
        assertEquals(0, factory.engines.size)
    }
}
