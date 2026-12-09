package com.mohabfawzy.agentdroid.ui.ai

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.ClaudeBackend
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ClaudeAppHandoffTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val shadow = shadowOf(app)
    private val handoff = AndroidClaudeAppHandoff(app)

    private fun install(sendFilter: Boolean = true, launcher: Boolean = true) {
        val pm = shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = CLAUDE_APP_PACKAGE })
        if (sendFilter) {
            pm.addResolveInfoForIntent(
                Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(CLAUDE_APP_PACKAGE),
                resolve("com.anthropic.claude.ShareActivity"),
            )
        }
        if (launcher) {
            pm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(CLAUDE_APP_PACKAGE),
                resolve("com.anthropic.claude.MainActivity"),
            )
        }
    }

    private fun resolve(cls: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = CLAUDE_APP_PACKAGE
            name = cls
        }
    }

    @Test
    fun sendBuildsTheShareIntent() {
        install()
        handoff.send("set an alarm for 7")
        val started = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_SEND, started.action)
        assertEquals("text/plain", started.type)
        assertEquals("set an alarm for 7", started.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(CLAUDE_APP_PACKAGE, started.`package`)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertNull(shadow.nextStartedActivity)
    }

    @Test
    fun sendFallsBackToTheLaunchActivityWhenShareDoesNotResolve() {
        install(sendFilter = false)
        handoff.send("hello")
        val started = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertEquals(CLAUDE_APP_PACKAGE, started.component?.packageName ?: started.`package`)
        assertNull(started.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun openStartsTheLaunchActivityInANewTask() {
        install()
        handoff.open()
        val started = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun notInstalledStartsNothingAndSaysSo() {
        assertFalse(handoff.isInstalled())
        handoff.send("hello")
        handoff.open()
        assertNull(shadow.nextStartedActivity)
        assertEquals(
            "Install the Claude app, or switch to your API key in Claude settings.",
            org.robolectric.shadows.ShadowToast.getTextOfLatestToast(),
        )
    }

    @Test
    fun isInstalledFollowsThePackage() {
        assertFalse(handoff.isInstalled())
        install()
        assertTrue(handoff.isInstalled())
    }

    @Test
    fun askInClaudeAppModeSendsTheTrimmedQuery() {
        val fake = FakeHandoff()
        val entry = AskClaudeEntry(flowOf(true), flowOf(AiSettings(backend = ClaudeBackend.ClaudeApp)), fake)
        entry.ask(app, "  weather in cairo ", ClaudeBackend.ClaudeApp)
        assertEquals(listOf("send:weather in cairo"), fake.calls)
        assertNull(shadow.nextStartedActivity)
    }

    @Test
    fun askInApiModeOpensTheChatNotTheClaudeApp() {
        val fake = FakeHandoff()
        val entry = AskClaudeEntry(flowOf(true), flowOf(AiSettings()), fake)
        entry.ask(app, "weather in cairo")
        assertTrue(fake.calls.isEmpty())
        assertNotNull(shadow.nextStartedActivity)
    }
}
