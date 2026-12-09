package com.mohabfawzy.agentdroid.ui.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import com.mohabfawzy.agentdroid.ai.R

/** The official Claude app: where the orb hands what the owner says or types in "Claude app" mode. */
interface ClaudeAppHandoff {
    fun isInstalled(): Boolean

    /** Opens the Claude app. If it isn't installed, says so where the owner is. */
    fun open()

    /** Opens the Claude app with [text]. Falls back to [open]. [text] is never logged. */
    fun send(text: String)
}

const val CLAUDE_APP_PACKAGE = "com.anthropic.claude"

/** Nothing here touches the network, and nothing is logged. Call it on the main thread (it may show a toast). */
class AndroidClaudeAppHandoff(context: Context) : ClaudeAppHandoff {
    private val context: Context = context.applicationContext

    override fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(CLAUDE_APP_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun open() {
        val launch = context.packageManager.getLaunchIntentForPackage(CLAUDE_APP_PACKAGE)
        if (launch == null || !start(launch)) notInstalled()
    }

    override fun send(text: String) {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .setPackage(CLAUDE_APP_PACKAGE)
        if (intent.resolveActivity(context.packageManager) == null || !start(intent)) open()
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun notInstalled() {
        Toast.makeText(context, R.string.ai_claude_app_missing, Toast.LENGTH_LONG).show()
    }
}
