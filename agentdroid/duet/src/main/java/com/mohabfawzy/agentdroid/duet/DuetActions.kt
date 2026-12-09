package com.mohabfawzy.agentdroid.duet

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * The only two things the launcher does to a Duet session: send the owner's text through the
 * notification's own free-form Reply, and open the session in Claude. There is deliberately no
 * API that takes an arbitrary action: approve, deny and every other button are never fired.
 * Nothing here logs; reply text and titles never leave the call.
 */
class DuetActions(
    private val context: Context,
    private val store: DuetStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val launchIntentFor: (String) -> Intent? = { context.packageManager.getLaunchIntentForPackage(it) },
    private val isLocked: () -> Boolean = {
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
    },
) {
    /** Call only after the Undo hold, with Home in front. A locked phone sends nothing. */
    fun reply(sessionId: String, text: String): ReplyResult {
        if (text.isBlank() || isLocked()) return ReplyResult.Failed
        val target = store.replyTarget(sessionId) ?: return ReplyResult.Gone
        val fillIn = Intent()
        val results = Bundle().apply { putCharSequence(target.remoteInput.resultKey, text) }
        RemoteInput.addResultsToIntent(arrayOf(target.remoteInput), fillIn, results)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return try {
            target.action.actionIntent.send(context, 0, fillIn)
            store.markReplied(sessionId, now())
            ReplyResult.Sent
        } catch (_: PendingIntent.CanceledException) {
            ReplyResult.Gone
        }
    }

    /** True if something was launched. */
    fun open(sessionId: String?): Boolean {
        val content = sessionId?.let { store.openIntent(it) }
        if (content != null && isActivity(content) && sendContent(content)) return true
        val launch = launchIntentFor(DUET_PACKAGE) ?: return false
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    // F24: only an activity content intent is sent; a broadcast or service one is never fired here.
    private fun isActivity(intent: PendingIntent): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || intent.isActivity

    private fun sendContent(intent: PendingIntent): Boolean = try {
        when {
            Build.VERSION.SDK_INT >= 36 -> intent.send(
                context, 0, null, null, null, null,
                ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
                ).toBundle()
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> intent.send(
                context, 0, null, null, null, null,
                ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                ).toBundle()
            )
            else -> intent.send(context, 0, null)
        }
        true
    } catch (_: PendingIntent.CanceledException) {
        false
    }
}
