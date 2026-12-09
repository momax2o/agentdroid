package com.mohabfawzy.agentdroid.home.artifacts

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.BrowserArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import com.mohabfawzy.agentdroid.home.seams.ArtifactLinks
import com.mohabfawzy.agentdroid.home.seams.OpenInBrowserTag
import com.mohabfawzy.agentdroid.home.undo.UndoQueue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class ArtifactsPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val honestLine = "Pinning isn't available in this build yet."

    private fun showContent(
        pinned: List<PinnedArtifact>,
        canPin: Boolean = false,
        surface: ArtifactSurface = RecordingSurface(),
        pageVisible: Boolean = true,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        onUnpin: (String) -> Unit = {},
    ) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                GlassTheme(reduceMotion = true) {
                    ArtifactsContent(
                        pinned = pinned,
                        canPin = canPin,
                        pageVisible = pageVisible,
                        surface = surface,
                        onUnpin = onUnpin,
                    )
                }
            }
        }
    }

    private var clock = 1_000L
    private fun queue() = UndoQueue({ clock })

    private fun showPage(source: FakeArtifactSource, queue: UndoQueue, surface: ArtifactSurface = RecordingSurface()) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                ArtifactsPage(
                    source = source,
                    surface = surface,
                    queue = queue,
                    undoTimeoutMillis = 5_000L,
                    pageVisible = true,
                )
            }
        }
    }

    private fun isSelected() = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)

    // --- Empty state ---------------------------------------------------------------------------------------

    @Test
    fun emptyStateExplainsPinning() {
        showContent(emptyList(), canPin = true)
        rule.onNodeWithText("Nothing pinned yet").assertExists()
        rule.onNodeWithText("In the Claude app", substring = true).assertExists()
        rule.onAllNodesWithText(honestLine).assertCountEquals(0)
        rule.onNodeWithTag(ArtifactTabsTag).assertDoesNotExist()
    }

    @Test
    fun cannotPinShowsHonestLine() {
        showContent(emptyList(), canPin = false)
        rule.onNodeWithText(honestLine).assertExists()
    }

    @Test
    fun pinNewSheetExplainsAndRepeatsTheHonestLine() {
        showContent(emptyList(), canPin = false)
        rule.onNodeWithTag(PinNewTag).performClick()
        rule.waitForIdle()
        // The empty state and the sheet both carry the explanation and the line.
        rule.onAllNodesWithText(honestLine).assertCountEquals(2)
        rule.onAllNodesWithText("In the Claude app", substring = true).assertCountEquals(2)
    }

    @Test
    fun pinNewSheetOmitsTheHonestLineWhenPinningWorks() {
        showContent(TestArtifacts.all, canPin = true)
        rule.onNodeWithTag(PinNewTag).performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("In the Claude app", substring = true).assertCountEquals(1)
        rule.onAllNodesWithText(honestLine).assertCountEquals(0)
    }

    // --- Tabs ----------------------------------------------------------------------------------------------

    @Test
    fun tabsAreAtBottomAnd48dp() {
        showContent(TestArtifacts.all)
        val surface = rule.onNodeWithTag(RecordingSurface.SurfaceTag).getBoundsInRoot()
        val tabs = rule.onNodeWithTag(ArtifactTabsTag).getBoundsInRoot()
        assertTrue("tabs ${tabs.top} sit below the content ${surface.bottom}", tabs.top >= surface.bottom)
        for (artifact in TestArtifacts.all) {
            val height = rule.onNodeWithTag(artifactTabTag(artifact.id)).getBoundsInRoot().height
            assertTrue("tab ${artifact.id} is ${height.value}dp tall", height >= 48.dp)
        }
    }

    @Test
    fun tabsStayAtLeast48dpAtTwiceTheFontScale() {
        showContent(TestArtifacts.all, fontScale = 2f)
        for (artifact in TestArtifacts.all.take(2)) {
            val height = rule.onNodeWithTag(artifactTabTag(artifact.id)).getBoundsInRoot().height
            assertTrue("tab ${artifact.id} is ${height.value}dp tall", height >= 48.dp)
        }
        rule.onNodeWithTag(PinNewTag).assertExists()
    }

    @Test
    fun tabsScrollSidewaysToReachTheLastOne() {
        showContent(TestArtifacts.all, fontScale = 2f)
        rule.onNodeWithTag(artifactTabTag("c")).assertDoesNotExist()
        rule.onNodeWithTag(ArtifactTabsTag).performScrollToNode(hasTestTag(artifactTabTag("c")))
        rule.waitForIdle()
        val height = rule.onNodeWithTag(artifactTabTag("c")).getBoundsInRoot().height
        assertTrue("the last tab is ${height.value}dp tall", height >= 48.dp)
    }

    @Test
    fun selectedTabIsMarkedAndTappingAnotherSelectsIt() {
        val surface = RecordingSurface()
        showContent(TestArtifacts.all, surface = surface)
        rule.onNodeWithTag(artifactTabTag("a")).assert(isSelected())
        rule.onNodeWithText("surface:a").assertExists()
        rule.onNodeWithTag(artifactTabTag("b")).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(artifactTabTag("b")).assert(isSelected())
        rule.onNodeWithTag(artifactTabTag("a")).assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        rule.onNodeWithText("surface:b").assertExists()
        rule.onAllNodesWithText("surface:a").assertCountEquals(0)
    }

    @Test
    fun tabOrderMirrorsInRtl() {
        showContent(TestArtifacts.all.take(2), direction = LayoutDirection.Rtl)
        val first = rule.onNodeWithTag(artifactTabTag("a")).getBoundsInRoot()
        val second = rule.onNodeWithTag(artifactTabTag("b")).getBoundsInRoot()
        assertTrue("first tab ${first.left} is right of the second ${second.left}", first.left > second.left)
    }

    @Test
    fun longPressOffersUnpin() {
        val unpinned = mutableListOf<String>()
        showContent(TestArtifacts.all, onUnpin = { unpinned += it })
        rule.onNodeWithTag(artifactTabTag("b")).performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals("nothing is unpinned by the press itself", emptyList<String>(), unpinned)
        rule.onNodeWithTag(UnpinActionTag).performClick()
        rule.waitForIdle()
        assertEquals(listOf("b"), unpinned)
    }

    @Test
    fun cancelInTheUnpinMenuUnpinsNothing() {
        val unpinned = mutableListOf<String>()
        showContent(TestArtifacts.all, onUnpin = { unpinned += it })
        rule.onNodeWithTag(artifactTabTag("b")).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag(UnpinCancelTag).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(UnpinActionTag).assertDoesNotExist()
        assertEquals(emptyList<String>(), unpinned)
    }

    // --- Held unpin ----------------------------------------------------------------------------------------

    @Test
    fun unpinIsHeldAndHidesTheTab() {
        val source = FakeArtifactSource(TestArtifacts.all)
        val q = queue()
        showPage(source, q)
        rule.onNodeWithTag(artifactTabTag("b")).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag(UnpinActionTag).performClick()
        rule.waitForIdle()
        assertEquals("nothing is unpinned while the hold runs", emptyList<String>(), source.unpins)
        val offer = q.current.value
        assertNotNull("the unpin is on the undo queue", offer)
        assertEquals("Trip plan removed", offer!!.label)
        rule.onNodeWithTag(artifactTabTag("b")).assertDoesNotExist()
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        assertEquals(listOf("b"), source.unpins)
    }

    @Test
    fun undoBringsTheTabBackAndUnpinsNothing() {
        val source = FakeArtifactSource(TestArtifacts.all)
        val q = queue()
        showPage(source, q)
        rule.onNodeWithTag(artifactTabTag("b")).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag(UnpinActionTag).performClick()
        rule.waitForIdle()
        val offer = q.current.value!!
        q.undo(offer.id)
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), source.unpins)
        rule.onNodeWithTag(artifactTabTag("b")).assertExists()
    }

    @Test
    fun aFailedUnpinBringsTheTabBackWithANotice() {
        val source = FakeArtifactSource(TestArtifacts.all).apply { failUnpin = true }
        val q = queue()
        showPage(source, q)
        rule.onNodeWithTag(artifactTabTag("b")).performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithTag(UnpinActionTag).performClick()
        rule.waitForIdle()
        val offer = q.current.value!!
        rule.runOnIdle { runBlocking { q.expire(offer.id) } }
        rule.waitForIdle()
        rule.onNodeWithTag(artifactTabTag("b")).assertExists()
        rule.onNodeWithText("Couldn't unpin Trip plan. Try again.").assertExists()
    }

    @Test
    fun theSourceEmittingDrivesTheTabs() {
        val source = FakeArtifactSource(emptyList())
        showPage(source, queue())
        rule.onNodeWithText("Nothing pinned yet").assertExists()
        source.pinnedFlow.value = TestArtifacts.all
        rule.waitForIdle()
        rule.onNodeWithTag(artifactTabTag("a")).assertExists()
        rule.onAllNodesWithText("Nothing pinned yet").assertCountEquals(0)
    }

    // --- Surface -------------------------------------------------------------------------------------------

    @Test
    fun surfaceGetsPageVisible() {
        val surface = RecordingSurface()
        var visible by mutableStateOf(true)
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                ArtifactsContent(
                    pinned = TestArtifacts.all,
                    canPin = false,
                    pageVisible = visible,
                    surface = surface,
                    onUnpin = {},
                )
            }
        }
        rule.waitForIdle()
        assertEquals("the surface is told the page is visible", true, surface.visibility.last())
        visible = false
        rule.waitForIdle()
        assertEquals("then that it is not", false, surface.visibility.last())
    }

    // --- Browser surface -----------------------------------------------------------------------------------

    private fun showBrowser(artifact: PinnedArtifact) {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                BrowserArtifactSurface.Content(artifact, pageVisible = true, modifier = androidx.compose.ui.Modifier)
            }
        }
    }

    private fun startedIntent(): Intent? =
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity

    @Test
    fun browserSurfaceOffersOpen() {
        showBrowser(TestArtifacts.b)
        rule.onNodeWithText("Trip plan").assertExists()
        rule.onNodeWithText("example.com").assertExists()
        rule.onNodeWithTag(OpenInBrowserTag).assertIsEnabled().performClick()
        val intent = startedIntent()
        assertNotNull("a browser was started", intent)
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals("https://example.com/trip?token=secret", intent.data.toString())
        assertTrue(intent.categories.orEmpty().contains(Intent.CATEGORY_BROWSABLE))
    }

    @Test
    fun browserSurfaceShowsTheHostOnly() {
        showBrowser(TestArtifacts.b)
        rule.onNodeWithText("example.com").assertExists()
        rule.onAllNodesWithText("token", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("https://", substring = true).assertCountEquals(0)
    }

    @Test
    fun browserSurfaceRefusesAScriptUrl() {
        showBrowser(PinnedArtifact("x", "Sneaky", "javascript:alert(1)"))
        rule.onNodeWithTag(OpenInBrowserTag).assertIsNotEnabled()
        rule.onNodeWithText("Nothing to open", substring = true).assertExists()
        rule.onAllNodesWithText("alert", substring = true).assertCountEquals(0)
        rule.onNodeWithTag(OpenInBrowserTag).performClick()
        assertNull("no activity is started for javascript:", startedIntent())
    }

    @Test
    fun browserSurfaceRefusesAnIntentUrlThatHasAHost() {
        showBrowser(PinnedArtifact("x", "Sneaky", "intent://scan/#Intent;scheme=zxing;package=com.evil;end"))
        rule.onNodeWithTag(OpenInBrowserTag).assertIsNotEnabled()
        rule.onNodeWithTag(OpenInBrowserTag).performClick()
        assertNull("no activity is started for intent:", startedIntent())
    }

    @Test
    fun browserSurfaceOpensAnUppercaseHttpsScheme() {
        showBrowser(PinnedArtifact("x", "Shouty", "HTTPS://Example.com/a"))
        rule.onNodeWithTag(OpenInBrowserTag).assertIsEnabled().performClick()
        assertEquals("https", startedIntent()!!.data!!.scheme)
    }

    // --- The scheme check ----------------------------------------------------------------------------------

    @Test
    fun onlyHttpAndHttpsAreOpenable() {
        for (url in listOf("http://example.com", "https://example.com/a?b=c", "HTTP://EXAMPLE.COM", "HtTpS://example.com")) {
            assertNotNull("$url opens", ArtifactLinks.browserIntent(url))
        }
        for (url in listOf(
            "javascript:alert(1)",
            "JAVASCRIPT:alert(1)",
            "intent://scan/#Intent;scheme=zxing;end",
            "file:///sdcard/secret.txt",
            "content://com.example/x",
            "ftp://example.com/x",
            "data:text/html,<b>x</b>",
            "market://details?id=x",
            "//example.com/no-scheme",
            "example.com",
            "",
            "https:",
            "https://",
            "https://evil.com\\@good.com/",
            "https://evil.com%5C@good.com/",
            "https://evil.com%5c@good.com/",
            "https://user@good.com/",
            "https://good.com	.evil.com/",
            "https://good.com%09.evil.com/",
            "https://good.com%0a.evil.com/",
            "https://good.com%0D.evil.com/",
            "https://ex ample.com/",
            "https://exa_mple.com/",
        )) {
            assertNull("$url is refused", ArtifactLinks.browserIntent(url))
        }
    }

    @Test
    fun backslashAuthorityCannotShowOneHostAndOpenAnother() {
        // Uri reads the host after the "\@" as good.com; a browser goes to evil.com.
        val url = "https://evil.com\\@good.com/"
        assertNull("displayed host for $url", ArtifactLinks.host(url))
        assertNull("intent for $url", ArtifactLinks.browserIntent(url))
    }

    @Test
    fun hostIsTheHostAndNothingElse() {
        assertEquals("example.com", ArtifactLinks.host("https://example.com:8443/path?q=1#frag"))
        assertEquals("[::1]", ArtifactLinks.host("https://[::1]:8080/x"))
        assertNull("userinfo is refused", ArtifactLinks.host("https://user:pw@example.com/path"))
        assertEquals("example.com", ArtifactLinks.host("HTTPS://Example.com/a")!!.lowercase())
        assertNull(ArtifactLinks.host("javascript:alert(1)"))
        assertFalse(ArtifactLinks.host("https://example.com/path?q=1")!!.contains("/"))
    }

    @Test
    fun requestedArtifactIsSelectedThenTheRequestIsConsumed() {
        val source = FakeArtifactSource(
            listOf(
                PinnedArtifact("a", "Alpha", "https://claude.ai/public/artifacts/a"),
                PinnedArtifact("b", "Beta", "https://claude.ai/public/artifacts/b"),
            ),
        )
        var consumed = 0
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                ArtifactsPage(
                    source = source,
                    surface = RecordingSurface(),
                    queue = queue(),
                    undoTimeoutMillis = 5_000L,
                    pageVisible = true,
                    requestedId = "b",
                    onRequestConsumed = { consumed++ },
                )
            }
        }
        rule.onNodeWithTag(artifactTabTag("b")).assert(isSelected())
        assertEquals(1, consumed)
    }
}
