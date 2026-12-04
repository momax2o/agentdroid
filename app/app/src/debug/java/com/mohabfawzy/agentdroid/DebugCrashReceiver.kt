package com.mohabfawzy.agentdroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Debug builds only: crashes the launcher process on demand so the
 * crash-loop guard can be tested from adb:
 *
 *   adb shell am broadcast -a com.mohabfawzy.agentdroid.debug.CRASH -p com.mohabfawzy.agentdroid.debug
 */
class DebugCrashReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CRASH) {
            throw IllegalStateException("debug crash via broadcast")
        }
    }

    companion object {
        const val ACTION_CRASH = "com.mohabfawzy.agentdroid.debug.CRASH"
    }
}
