package com.mohabfawzy.agentdroid.ui.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.ui.labelRes
import com.mohabfawzy.agentdroid.data.AskTarget

/**
 * The apps on this phone the orb hands what the owner says or types to: Claude, ChatGPT, MausBot.
 * [AskTarget.Agentdroid] is the launcher's own chat, not an app: it is always "installed", and
 * [open] and [send] do nothing for it (the chat sheet is opened by the caller).
 */
interface AppHandoff {
    fun isInstalled(target: AskTarget): Boolean

    /** Opens [target]'s app. If it isn't installed, says so where the owner is. */
    fun open(target: AskTarget)

    /** Opens [target]'s app with [text] shared into it. Falls back to [open]. [text] is never logged. */
    fun send(target: AskTarget, text: String)
}

/**
 * Text goes to an app only through the public Android share intent (ACTION_SEND text/plain, to that
 * app's package). Nothing here opens a socket or talks to another device, and nothing is logged.
 * Call it on the main thread (it may show a toast).
 */
class AndroidAppHandoff(context: Context) : AppHandoff {
    private val context: Context = context.applicationContext

    override fun isInstalled(target: AskTarget): Boolean {
        val pkg = target.packageName ?: return true
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    override fun open(target: AskTarget) {
        val pkg = target.packageName ?: return
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null || !start(launch)) notInstalled(target)
    }

    override fun send(target: AskTarget, text: String) {
        val pkg = target.packageName ?: return
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .setPackage(pkg)
        if (intent.resolveActivity(context.packageManager) == null || !start(intent)) open(target)
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun notInstalled(target: AskTarget) {
        val name = context.getString(target.labelRes)
        Toast.makeText(context, context.getString(R.string.ai_target_missing, name), Toast.LENGTH_LONG).show()
    }
}
