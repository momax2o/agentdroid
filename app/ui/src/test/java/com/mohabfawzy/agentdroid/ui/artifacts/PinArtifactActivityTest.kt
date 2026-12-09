package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.home.artifacts.PrefsArtifactSource
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowToast

private const val NoLinkCopy = "There's no web link to pin in what you shared."
private const val SharedLink = "https://claude.ai/public/artifacts/abc"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PinArtifactActivityTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var prefs: AgentdroidPrefs

    @Before
    fun setUp() {
        dir = File.createTempFile("pin-artifact", "").also {
            it.delete()
            it.mkdirs()
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        prefs = AgentdroidPrefs.forFile(File(dir, "agentdroid_settings.json"), scope)
        startKoin {
            modules(module { single { PrefsArtifactSource(prefs, { 1_000L }, { "id-1" }) } })
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun sheet(host: String?, title: String, onPin: (String) -> Unit = {}, onCancel: () -> Unit = {}) {
        composeRule.setContent {
            GlassMaterialTheme {
                PinArtifactSheet(host = host, initialTitle = title, onPin = onPin, onCancel = onCancel)
            }
        }
    }

    @Test
    fun sheetPrefillsTitleAndShowsHostNotFullUrl() {
        sheet(host = "claude.ai", title = "Budget")
        composeRule.onNodeWithText("claude.ai").assertTextEquals("claude.ai")
        composeRule.onNodeWithTag(PinTitleTag).assertTextContains("Budget")
        composeRule.onAllNodesWithText("https://", substring = true).assertCountEquals(0)
    }

    @Test
    fun textWithoutHttpsLinkShowsNothingToPinAndPinDisabled() {
        sheet(host = null, title = "")
        composeRule.onNodeWithText(NoLinkCopy).assertTextEquals(NoLinkCopy)
        composeRule.onNodeWithTag(PinButtonTag).assertIsNotEnabled()
    }

    @Test
    fun cancelFinishesWithoutWriting() {
        var cancelled = false
        var pinnedTitle: String? = null
        sheet(host = "claude.ai", title = "Budget", onPin = { pinnedTitle = it }, onCancel = { cancelled = true })
        composeRule.onNodeWithText("Cancel").performClick()
        assertTrue(cancelled)
        assertNull(pinnedTitle)
    }

    @Test
    fun pinStoresAndFinishesWithToast() {
        val scenario = shareInto(subject = "Budget", text = "Check this out $SharedLink (via Claude)")
        scenario.onActivity { it.pin("Budget") }
        awaitFinished(scenario)
        assertEquals("Pinned to Artifacts", ShadowToast.getTextOfLatestToast().toString())
        val stored = runBlocking { prefs.artifacts.first() }
        assertEquals(listOf(SharedLink), stored.map { it.url })
        assertEquals(listOf("Budget"), stored.map { it.title })
    }

    @Test
    fun neverLogsTheUrlOrTitle() {
        val scenario = shareInto(subject = "Budget", text = "Look $SharedLink")
        scenario.onActivity { it.pin("Budget") }
        awaitFinished(scenario)
        ShadowLog.getLogs().forEach { entry ->
            assertFalse(entry.msg.orEmpty().contains("claude.ai"))
            assertFalse(entry.msg.orEmpty().contains("Budget"))
        }
    }

    private fun shareInto(subject: String, text: String): ActivityScenario<PinArtifactActivity> {
        val intent = Intent(ApplicationProvider.getApplicationContext(), PinArtifactActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, text)
        return ActivityScenario.launch(intent)
    }

    /** Pumps the main looper until the pin has finished the activity, or fails. */
    private fun awaitFinished(scenario: ActivityScenario<PinArtifactActivity>) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            var finishing = false
            scenario.onActivity { finishing = it.isFinishing }
            if (finishing) return
            Thread.sleep(10)
        }
        fail("pin did not finish")
    }
}
