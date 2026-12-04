package com.mohabfawzy.agentdroid.ai.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.data.SpeechLanguage

/**
 * On-device speech input. The recognizer exists only between [start] and the first
 * `Final`, `Failed` or [cancel]; nothing is held while idle. Main thread only.
 */
@SuppressLint("NewApi")
class AndroidSpeechInput(
    private val context: Context,
    private val createRecognizer: (Context) -> SpeechRecognizer = { SpeechRecognizer.createOnDeviceSpeechRecognizer(it) },
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : SpeechInput {
    private var recognizer: SpeechRecognizer? = null

    override fun availability(): SpeechAvailability = when {
        sdkInt < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ->
            SpeechAvailability.NoOnDeviceRecognizer
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            SpeechAvailability.NoPermission
        else -> SpeechAvailability.Ready
    }

    override fun start(language: SpeechLanguage, onEvent: (SpeechEvent) -> Unit) {
        cancel()
        val created = try {
            createRecognizer(context)
        } catch (_: RuntimeException) {
            onEvent(SpeechEvent.Failed(AiError.SpeechUnavailable))
            return
        }
        recognizer = created
        created.setRecognitionListener(
            speechListener { event ->
                // Late events from a recognizer that was cancelled or replaced are dropped.
                if (recognizer !== created) return@speechListener
                if (event is SpeechEvent.Final || event is SpeechEvent.Failed) release()
                onEvent(event)
            },
        )
        created.startListening(recognizerIntent(language, sdkInt))
    }

    override fun stop() {
        recognizer?.stopListening()
    }

    override fun cancel() {
        val current = recognizer ?: return
        recognizer = null
        current.cancel()
        current.destroy()
    }

    override fun downloadLanguage(language: SpeechLanguage) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) return
        val downloader = try {
            createRecognizer(context)
        } catch (_: RuntimeException) {
            return
        }
        val languages = if (language == SpeechLanguage.Auto) {
            listOf(SpeechLanguage.English, SpeechLanguage.ArabicEgypt)
        } else {
            listOf(language)
        }
        languages.forEach { downloader.triggerModelDownload(recognizerIntent(it, sdkInt)) }
        // The download request has no completion callback below API 34, so the client is
        // kept just long enough for the system to take the request, then destroyed.
        Handler(Looper.getMainLooper()).postDelayed({ downloader.destroy() }, DOWNLOADER_HOLD_MILLIS)
    }

    private fun release() {
        val current = recognizer ?: return
        recognizer = null
        current.destroy()
    }

    private companion object {
        const val DOWNLOADER_HOLD_MILLIS = 60_000L
    }
}
