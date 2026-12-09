package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.Context
import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.glass.theme.GlassMaterialTheme
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import java.io.File
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.graphics.Bitmap

private val Chart = PinnedArtifact("a1", "Chart", "https://claude.ai/public/artifacts/abc")
private const val SnapshotTag = ArtifactSnapshotTag
private const val SignInCopy = "Sign in to view"
private const val SignInButton = "Sign in"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WebArtifactSurfaceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var snapshots: ArtifactSnapshots
    private lateinit var host: ArtifactWebHost
    private var built = 0
    private var last: PausableWebView? = null
    private var online = true

    @Before
    fun setUp() {
        snapshots = ArtifactSnapshots(temp.root.resolve("snapshots"))
        host = ArtifactWebHost(context) { ctx ->
            built++
            PausableWebView(ctx).also { last = it }
        }
    }

    private fun surface(session: ArtifactSession = CookieArtifactSession { null }) =
        WebArtifactSurface(host, snapshots, session) { online }

    private fun show(
        artifact: PinnedArtifact = Chart,
        session: ArtifactSession = CookieArtifactSession { null },
        visible: Boolean = true,
    ) {
        composeRule.setContent {
            GlassMaterialTheme {
                Box(Modifier.size(360.dp, 640.dp)) {
                    surface(session).Content(artifact, visible, Modifier.fillMaxSize())
                }
            }
        }
    }

    private fun saveSnapshot(id: String, at: Long) {
        snapshots.save(id, Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888), at)
    }

    @Test
    fun snapshotShowsUntilDrawnThenLiveView() {
        saveSnapshot(Chart.id, System.currentTimeMillis())
        show()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SnapshotTag).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag(SnapshotTag).assertIsDisplayed()

        composeRule.runOnIdle { host.markDrawn(Chart.url) }

        composeRule.onAllNodesWithTag(SnapshotTag).assertCountEquals(0)
    }

    @Test
    fun offlineShowsSnapshotWithOfflineLastUpdatedLabel() {
        online = false
        saveSnapshot(Chart.id, at(10, 42))
        show()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SnapshotTag).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Offline · last updated 10:42").assertIsDisplayed()
        composeRule.onNodeWithTag(SnapshotTag).assertIsDisplayed()
    }

    @Test
    fun offlineWithoutSnapshotShowsOfflineLineNotSpinner() {
        online = false
        show()
        composeRule.onNodeWithText("You're offline. Connect to see this artifact.").assertIsDisplayed()
        assertEquals(0, built)
    }

    @Test
    fun needsSignInShowsSignInToViewWithButtonOpeningSignIn() {
        show()
        composeRule.runOnIdle {
            val view = host.view()
            view.webViewClient.onPageStarted(view, "https://claude.ai/login", null)
        }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText(SignInCopy).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText(SignInCopy).assertIsDisplayed()
        composeRule.onNodeWithText(SignInButton).performClick()

        val started = shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(ArtifactSignInActivity::class.java.name, started.component?.className)
    }

    @Test
    fun goneShowsLinkNoLongerAvailableWithUnpinHint() {
        show(artifact = PinnedArtifact("g1", "Old", "http://claude.ai/public/artifacts/old"))
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Link no longer available").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Link no longer available").assertIsDisplayed()
        composeRule.onNodeWithText("Unpin it to remove it from this page.").assertIsDisplayed()
    }

    @Test
    fun crashedShowsReloadWhichRebuildsTheView() {
        show()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(ArtifactLiveViewTag).fetchSemanticsNodes().isNotEmpty() }
        composeRule.runOnIdle { host.onRendererGone() }
        composeRule.onNodeWithText("This page stopped working.").assertIsDisplayed()
        assertEquals(1, built)

        composeRule.onNodeWithText("Reload").performClick()

        composeRule.runOnIdle {
            assertEquals(2, built)
            assertEquals(WebState.Loading(Chart.url), host.state.value)
        }
    }

    @Test
    fun leavingThePagePausesTheHost() {
        var visible by mutableStateOf(true)
        composeRule.setContent {
            GlassMaterialTheme {
                Box(Modifier.size(360.dp, 640.dp)) {
                    surface().Content(Chart, visible, Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(ArtifactLiveViewTag).fetchSemanticsNodes().isNotEmpty() }
        composeRule.runOnIdle { host.markDrawn(Chart.url) }

        composeRule.runOnIdle { visible = false }
        composeRule.waitForIdle()

        composeRule.waitUntil(5_000) { last?.paused == true }
    }

    @Test
    fun aLaidOutViewIsSavedAsAPictureWithTheTimeItWasTaken() {
        val view = View(context).also { it.layout(0, 0, 120, 200) }
        val taken = at(9, 5)
        runBlocking { captureSnapshot(snapshots, view, Chart.id, taken) }
        assertEquals(taken, snapshots.load(Chart.id)!!.at)
    }

    @Test
    fun aViewThatWasNeverLaidOutIsNotSaved() {
        val view = View(context)
        runBlocking { captureSnapshot(snapshots, view, Chart.id, 0L) }
        assertNull(snapshots.load(Chart.id))
    }

    @Test
    fun aPageThatIsNotShownDoesNotLoadTheArtifact() {
        show(visible = false)
        composeRule.waitForIdle()
        assertEquals(0, built)
        assertEquals(null, snapshots.load(Chart.id))
    }

    private fun at(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private class PausableWebView(context: Context) : WebView(context) {
    var paused = false

    override fun onPause() {
        paused = true
        super.onPause()
    }

    override fun onResume() {
        paused = false
        super.onResume()
    }
}
