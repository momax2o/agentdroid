package com.mohabfawzy.agentdroid.ui.ai

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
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
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class AppHandoffTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val shadow = shadowOf(app)
    private val handoff = AndroidAppHandoff(app)

    private val appTargets = listOf(AskTarget.ClaudeApp, AskTarget.ChatGpt, AskTarget.MausBot)

    private fun pkg(target: AskTarget) = target.packageName!!

    private fun install(target: AskTarget, sendFilter: Boolean = true, launcher: Boolean = true) {
        val pm = shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg(target) })
        if (sendFilter) {
            pm.addResolveInfoForIntent(
                Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg(target)),
                resolve(target, "ShareActivity"),
            )
        }
        if (launcher) {
            pm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg(target)),
                resolve(target, "MainActivity"),
            )
        }
    }

    private fun resolve(target: AskTarget, cls: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = pkg(target)
            name = "${pkg(target)}.$cls"
        }
    }

    @Test
    fun theTargetsAreTheRightPackages() {
        assertEquals("com.anthropic.claude", pkg(AskTarget.ClaudeApp))
        assertEquals("com.openai.chatgpt", pkg(AskTarget.ChatGpt))
        assertEquals("com.openmausbot.companion", pkg(AskTarget.MausBot))
        assertNull(AskTarget.Agentdroid.packageName)
    }

    @Test
    fun sendBuildsTheShareIntentForEachApp() {
        for (target in appTargets) {
            install(target)
            handoff.send(target, "set an alarm for 7")
            val started = shadow.nextStartedActivity
            assertEquals(Intent.ACTION_SEND, started.action)
            assertEquals("text/plain", started.type)
            assertEquals("set an alarm for 7", started.getStringExtra(Intent.EXTRA_TEXT))
            assertEquals(pkg(target), started.`package`)
            assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
            assertNull(shadow.nextStartedActivity)
        }
    }

    @Test
    fun sendFallsBackToTheLaunchActivityWhenShareDoesNotResolve() {
        install(AskTarget.MausBot, sendFilter = false)
        handoff.send(AskTarget.MausBot, "hello")
        val started = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertEquals(pkg(AskTarget.MausBot), started.component?.packageName ?: started.`package`)
        assertNull(started.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun openStartsTheLaunchActivityInANewTask() {
        install(AskTarget.ChatGpt)
        handoff.open(AskTarget.ChatGpt)
        val started = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun notInstalledStartsNothingAndNamesTheApp() {
        assertFalse(handoff.isInstalled(AskTarget.ChatGpt))
        handoff.send(AskTarget.ChatGpt, "hello")
        assertNull(shadow.nextStartedActivity)
        assertEquals(
            "ChatGPT isn't installed. Pick another app in Claude settings.",
            ShadowToast.getTextOfLatestToast(),
        )
        handoff.open(AskTarget.MausBot)
        assertEquals(
            "MausBot isn't installed. Pick another app in Claude settings.",
            ShadowToast.getTextOfLatestToast(),
        )
        assertNull(shadow.nextStartedActivity)
    }

    @Test
    fun isInstalledFollowsEachPackage() {
        assertFalse(handoff.isInstalled(AskTarget.ClaudeApp))
        install(AskTarget.ClaudeApp)
        assertTrue(handoff.isInstalled(AskTarget.ClaudeApp))
        assertFalse(handoff.isInstalled(AskTarget.MausBot))
    }

    @Test
    fun agentdroidIsNotAnAppSoItIsAlwaysThereAndStartsNothing() {
        assertTrue(handoff.isInstalled(AskTarget.Agentdroid))
        handoff.open(AskTarget.Agentdroid)
        handoff.send(AskTarget.Agentdroid, "hi")
        assertNull(shadow.nextStartedActivity)
    }

    @Test
    fun askWithAnAppTargetSendsTheTrimmedQuery() {
        val fake = FakeHandoff()
        val entry = AskClaudeEntry(flowOf(true), flowOf(AiSettings(defaultTarget = AskTarget.ChatGpt)), fake)
        entry.ask(app, "  weather in cairo ", AskTarget.ChatGpt)
        assertEquals(listOf("send:ChatGpt:weather in cairo"), fake.calls)
        assertNull(shadow.nextStartedActivity)
    }

    @Test
    fun askWithAgentdroidOpensTheChatNotAnApp() {
        val fake = FakeHandoff()
        val entry = AskClaudeEntry(flowOf(true), flowOf(AiSettings()), fake)
        entry.ask(app, "weather in cairo")
        assertTrue(fake.calls.isEmpty())
        assertNotNull(shadow.nextStartedActivity)
    }
}
