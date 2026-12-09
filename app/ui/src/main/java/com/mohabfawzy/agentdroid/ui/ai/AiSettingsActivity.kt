package com.mohabfawzy.agentdroid.ui.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.safemode.SafeModeActivity

/** Stub: Task 10 replaces it with the Claude settings. Back finishes it. */
class AiSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        if (SafeModeActivity.redirectIfActive(this)) {
            super.onCreate(null)
            return
        }
        super.onCreate(savedInstanceState)
        setContent { GlassMaterialTheme { Box {} } }
    }
}
