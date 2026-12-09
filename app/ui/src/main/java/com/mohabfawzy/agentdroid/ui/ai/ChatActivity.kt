package com.mohabfawzy.agentdroid.ui.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohabfawzy.agentdroid.ai.chat.ChatEngine
import com.mohabfawzy.agentdroid.ai.voice.AnswerSpeaker
import com.mohabfawzy.agentdroid.ai.voice.SpeechInput
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.safemode.SafeModeActivity
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * The Claude sheet, over Home. [ChatStart] arrives as a JSON extra. A start is acted on once:
 * [startId] counts the starts this activity has been given and is saved, so a rotation or a
 * restore does not send the same words again.
 */
class ChatActivity : ComponentActivity(), KoinComponent {
    private var start by mutableStateOf<ChatStart>(ChatStart.Keyboard)
    private var startId by mutableStateOf(0)
    private var redirected = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Safe mode: Koin is not started. Open SafeModeActivity and finish (see SharedLauncherActivity).
        if (SafeModeActivity.redirectIfActive(this)) {
            redirected = true
            super.onCreate(null)
            return
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        start = chatStartFromJson(intent.getStringExtra(EXTRA_START))
        startId = savedInstanceState?.getInt(STATE_START_ID, 0) ?: 0
        setContent {
            GlassMaterialTheme {
                ChatScreen(
                    start = start,
                    startId = startId,
                    onFinish = ::finish,
                    onOpenSettings = { startActivity(Intent(this, AiSettingsActivity::class.java)) },
                )
            }
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (redirected) return
        setIntent(intent)
        start = chatStartFromJson(intent.getStringExtra(EXTRA_START))
        startId += 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_START_ID, startId)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!redirected && isFinishing) {
            // Leaving for good (not a rotation): stop the turn, the voice and the recognizer.
            get<ChatEngine>().cancel()
            get<AnswerSpeaker>().shutdown()
            get<SpeechInput>().cancel()
        }
    }

    companion object {
        private const val EXTRA_START = "agentdroid.chat.start"
        private const val STATE_START_ID = "agentdroid.chat.start_id"

        fun intent(context: Context, start: ChatStart): Intent =
            Intent(context, ChatActivity::class.java).putExtra(EXTRA_START, start.toJson())
    }
}
