package com.mohabfawzy.agentdroid.ai.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

private val urlPattern = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val markdownPattern = Regex("[*#`_]")
private val whitespacePattern = Regex("\\s+")

/** The text as it should be said aloud: no markdown marks or links, one space between words. */
fun speakableText(text: String): String =
    text.replace(urlPattern, " ").replace(markdownPattern, " ").replace(whitespacePattern, " ").trim()

/** Arabic script (U+0600..U+06FF) anywhere in [text] speaks as Egyptian Arabic; anything else in the device locale. */
fun speechLocale(text: String): Locale =
    if (text.any { it in '\u0600'..'\u06FF' }) Locale.Builder().setLanguage("ar").setRegion("EG").build()
    else Locale.getDefault()

/** Splits at the last space within [max] characters, or hard-cuts a word longer than [max]. */
internal fun chunkForSpeech(text: String, max: Int): List<String> {
    require(max > 0)
    val chunks = mutableListOf<String>()
    var rest = text
    while (rest.length > max) {
        var cut = rest.lastIndexOf(' ', max)
        if (cut <= 0) {
            cut = max
            if (rest[cut - 1].isHighSurrogate()) cut--
            if (cut == 0) cut = max
        }
        chunks += rest.substring(0, cut).trimEnd()
        rest = rest.substring(cut).trimStart()
    }
    if (rest.isNotEmpty()) chunks += rest
    return chunks
}

/**
 * Speaks answers aloud. The engine is created on the first [speak], never before, and
 * released by [shutdown]. Main thread only. The spoken text is never logged.
 */
class AnswerSpeaker(
    private val context: Context,
    private val createTts: (Context, TextToSpeech.OnInitListener) -> TextToSpeech = ::TextToSpeech,
) {
    /** One engine and what it is waiting for. */
    private class Session {
        var engine: TextToSpeech? = null
        var status: Int? = null
        var ready = false
        var pending: String? = null
    }

    private var session: Session? = null

    /** Speaks [text] now, replacing anything being said. Before the engine is ready only the latest text is kept. */
    fun speak(text: String) {
        val clean = speakableText(text)
        if (clean.isEmpty()) return
        val current = session ?: startSession()
        // Init can fail inside startSession and drop the session; a failed speak is dropped.
        if (session !== current) return
        current.pending = clean
        if (current.ready) speakPending(current)
    }

    /** Silences the speaker and forgets any text still waiting for the engine. */
    fun stop() {
        val current = session ?: return
        current.pending = null
        if (current.ready) current.engine?.stop()
    }

    /** Releases the engine. A later [speak] creates a new one. */
    fun shutdown() {
        val current = session ?: return
        session = null
        current.pending = null
        current.engine?.apply {
            if (current.ready) stop()
            shutdown()
        }
    }

    private fun startSession(): Session {
        val created = Session()
        session = created
        // The init callback may fire before the factory returns (engine still null); it is
        // then handled right after.
        created.engine = createTts(context) { status ->
            created.status = status
            if (created.engine != null) onInit(created)
        }
        if (created.status != null) onInit(created)
        return created
    }

    private fun onInit(init: Session) {
        if (session !== init) {
            // Shut down while the engine was starting: release it, speak nothing.
            init.engine?.shutdown()
            return
        }
        if (init.status != TextToSpeech.SUCCESS) {
            session = null
            init.pending = null
            init.engine?.shutdown()
            return
        }
        init.ready = true
        speakPending(init)
    }

    private fun speakPending(ready: Session) {
        val engine = ready.engine ?: return
        val text = ready.pending ?: return
        ready.pending = null
        when (engine.setLanguage(speechLocale(text))) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> return
        }
        val limit = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1)
        chunkForSpeech(text, limit).forEachIndexed { index, chunk ->
            engine.speak(
                chunk,
                if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null,
                "agentdroid-answer-$index",
            )
        }
    }
}
