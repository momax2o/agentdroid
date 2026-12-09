package com.mohabfawzy.agentdroid.ai.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.ai.api.ConnectionTestResult
import com.mohabfawzy.agentdroid.ai.api.ModelCatalog
import com.mohabfawzy.agentdroid.ai.chat.UsageSummary
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.ai.model.Usage
import com.mohabfawzy.agentdroid.data.AiSettings
import com.mohabfawzy.agentdroid.data.AskTarget
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiSettingsContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val usage = UsageSummary(tokens = 12_345, costUsd = 0.314, unpriced = false)

    private fun state(
        keyLastFour: String? = "abcd",
        test: TestState = TestState.Idle,
        settings: AiSettings = AiSettings(),
        replacePrompt: ReplacePrompt? = null,
        keyLocked: Boolean = false,
        notInstalled: Set<AskTarget> = emptySet(),
        artifactsSignedIn: Boolean = false,
    ) = AiSettingsState(keyLastFour, settings, usage, test, replacePrompt, keyLocked, notInstalled, artifactsSignedIn)

    private fun show(
        state: AiSettingsState,
        callbacks: AiSettingsCallbacks = callbacks(),
        fontScale: Float? = null,
    ) {
        rule.setContent {
            val inner: @Composable () -> Unit = {
                GlassTheme(reduceMotion = true, arabic = false) { AiSettingsContent(state, callbacks) }
            }
            if (fontScale == null) {
                inner()
            } else {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScale)) { inner() }
            }
        }
    }

    private fun callbacks(
        onPasteKey: () -> Unit = {},
        onRemoveKey: () -> Unit = {},
        onClearHistory: () -> Unit = {},
        onConfirmReplace: () -> Unit = {},
        onDismissReplace: () -> Unit = {},
        onArtifactsSignIn: () -> Unit = {},
        onArtifactsSignOut: () -> Unit = {},
    ) = AiSettingsCallbacks(
        onPasteKey = onPasteKey, onRemoveKey = onRemoveKey, onTest = {}, onModel = {}, onVoiceInput = {},
        onLanguage = {}, onSpeak = {}, onClearHistory = onClearHistory, onBack = {},
        onConfirmReplace = onConfirmReplace, onDismissReplace = onDismissReplace,
        onArtifactsSignIn = onArtifactsSignIn, onArtifactsSignOut = onArtifactsSignOut,
    )

    @Test
    fun artifactsCardShowsSignInWhenSignedOut() {
        var signInTapped = false
        show(state(artifactsSignedIn = false), callbacks(onArtifactsSignIn = { signInTapped = true }))
        rule.onNodeWithText("Artifacts").assertExists()
        rule.onNodeWithText("Not signed in").assertExists()
        rule.onNodeWithTag(ArtifactsSignInTag).performScrollTo().performClick()
        assertTrue(signInTapped)
    }

    @Test
    fun artifactsCardShowsSignOutAndStatusWhenSignedIn() {
        var signOutTapped = false
        show(state(artifactsSignedIn = true), callbacks(onArtifactsSignOut = { signOutTapped = true }))
        rule.onNodeWithText("Signed in to claude.ai").assertExists()
        rule.onNodeWithTag(ArtifactsSignOutTag).performScrollTo().performClick()
        assertTrue(signOutTapped)
    }

    @Test
    fun fourTargetRowsRenderWithTheirNotesAndSelectionCallsBack() {
        val picked = mutableListOf<AskTarget>()
        show(state(), AiSettingsCallbacks(
            onPasteKey = {}, onRemoveKey = {}, onTest = {}, onModel = {}, onDefaultTarget = { picked += it },
            onVoiceInput = {}, onLanguage = {}, onSpeak = {}, onClearHistory = {}, onBack = {},
        ))
        rule.onNodeWithText("Send to by default").assertExists()
        for (target in AskTarget.entries) rule.onNodeWithTag(targetRowTag(target)).assertExists()
        rule.onNodeWithText("Can set alarms, text and call for you. Billed per use by Anthropic.").assertExists()
        rule.onNodeWithText("Opens the Claude app with what you said. Uses your subscription.").assertExists()
        rule.onNodeWithText("Opens ChatGPT with what you said.").assertExists()
        rule.onNodeWithText("Opens MausBot with what you said.").assertExists()
        rule.onNodeWithText("Hold the orb, then slide onto an app before you let go to send there instead.").assertExists()
        rule.onNodeWithTag(targetRowTag(AskTarget.Agentdroid)).assertIsSelected()
        rule.onNodeWithTag(targetRowTag(AskTarget.ChatGpt)).performScrollTo().performClick()
        assertEquals(listOf(AskTarget.ChatGpt), picked)
    }

    @Test
    fun theDefaultTargetShowsItSelected() {
        show(state(settings = AiSettings(defaultTarget = AskTarget.MausBot)))
        rule.onNodeWithTag(targetRowTag(AskTarget.MausBot)).assertIsSelected()
    }

    @Test
    fun notInstalledLineShowsForAMissingAppAndItCanStillBePicked() {
        val picked = mutableListOf<AskTarget>()
        show(
            state(notInstalled = setOf(AskTarget.ChatGpt)),
            AiSettingsCallbacks(
                onPasteKey = {}, onRemoveKey = {}, onTest = {}, onModel = {}, onDefaultTarget = { picked += it },
                onVoiceInput = {}, onLanguage = {}, onSpeak = {}, onClearHistory = {}, onBack = {},
            ),
        )
        rule.onNodeWithText("Not installed").assertExists()
        rule.onAllNodes(androidx.compose.ui.test.hasText("Opens ChatGPT", substring = true)).assertCountEquals(0)
        rule.onNodeWithTag(targetRowTag(AskTarget.ChatGpt)).performScrollTo().performClick()
        assertEquals(listOf(AskTarget.ChatGpt), picked)
    }

    @Test
    fun showsLastFourNeverAField() {
        show(state())
        rule.onNodeWithText("Key ends in …abcd").assertExists()
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun noKeyShowsPasteHint() {
        show(state(keyLastFour = null))
        rule.onNodeWithText("No key yet", substring = true).assertExists()
        rule.onNodeWithTag(PasteKeyTag).assertExists()
        // Remove stays reachable: it heals a failed save or a broken Keystore alias.
        rule.onNodeWithTag(RemoveKeyTag).assertExists()
    }

    @Test
    fun removeKeyAndClearHistoryAreNeverRedFilled() {
        show(state())
        for (tag in listOf(RemoveKeyTag, ClearHistoryTag)) {
            val px = rule.onNodeWithTag(tag).performScrollTo().captureToImage().toPixelMap()
            var red = 0
            for (x in 0 until px.width) for (y in 0 until px.height) {
                val c = px[x, y]
                if (c.red > 0.9f && c.green < 0.35f && c.blue < 0.3f) red++
            }
            assertEquals("$tag has red pixels", 0, red)
        }
    }

    @Test
    fun lockedKeyHasItsOwnLine() {
        show(state(keyLastFour = null, keyLocked = true))
        rule.onNodeWithText("Unlock your phone", substring = true).assertExists()
        rule.onAllNodes(androidx.compose.ui.test.hasText("No key yet", substring = true)).assertCountEquals(0)
    }

    @Test
    fun removeAsksToConfirm() {
        var removed = 0
        show(state(), callbacks(onRemoveKey = { removed++ }))
        rule.onNodeWithTag(RemoveKeyTag).performScrollTo().performClick()
        assertEquals("nothing is removed before the confirm", 0, removed)
        rule.onNodeWithText("Remove the API key from this phone?").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(0, removed)
        rule.onNodeWithTag(RemoveKeyTag).performScrollTo().performClick()
        rule.onNodeWithText("Remove").performClick()
        assertEquals(1, removed)
    }

    @Test
    fun replaceAsksBeforeOverwriting() {
        var confirmed = 0
        show(
            state(replacePrompt = ReplacePrompt(oldLastFour = "abcd", newLastFour = "wxyz")),
            callbacks(onConfirmReplace = { confirmed++ }),
        )
        rule.onNodeWithText("Replace the saved key ending …abcd with the one ending …wxyz?").assertIsDisplayed()
        rule.onNodeWithText("Replace").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun clearAsksToConfirmWithUsageNote() {
        var cleared = 0
        show(state(), callbacks(onClearHistory = { cleared++ }))
        rule.onNodeWithTag(ClearHistoryTag).performScrollTo().performClick()
        assertEquals(0, cleared)
        rule.onNodeWithText("Usage totals stay.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun testOkShowsTimings() {
        val ok = ConnectionTestResult.Ok("claude-opus-5-5", firstTextMillis = 850, totalMillis = 1420, usage = Usage(1, 1))
        show(state(test = TestState.Done(ok)))
        rule.onNodeWithText("first word 0.9 s · done 1.4 s", substring = true).assertExists()
    }

    @Test
    fun testRunningAndFailureLines() {
        show(state(test = TestState.Running))
        rule.onNodeWithText("Testing…").assertExists()
    }

    @Test
    fun testFailureShowsErrorLine() {
        show(state(test = TestState.Done(ConnectionTestResult.Failed(AiError.ProviderDown))))
        rule.onNodeWithTag(TestResultTag).assertExists()
    }

    @Test
    fun modelRowsInCatalogOrder() {
        show(state(settings = AiSettings(model = "claude-sonnet-5-5")))
        val tags = rule.onAllNodes(
            SemanticsMatcher("model row") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("ai-settings-model-") == true },
        ).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
        assertEquals(ModelCatalog.all.map { modelRowTag(it.id) }, tags)
        rule.onNodeWithTag(modelRowTag("claude-sonnet-5-5")).performScrollTo()
        rule.onNodeWithTag(modelRowTag("claude-sonnet-5-5")).assertIsSelected()
        // The default is marked at runtime.
        rule.onNodeWithTag(modelRowTag(ModelCatalog.DEFAULT)).assertExists()
    }

    @Test
    fun usageLineHasProviderTokensAndCost() {
        show(state())
        rule.onNodeWithText("Claude · 12,345 tokens · about $0.31").performScrollTo().assertExists()
    }

    @Test
    fun pasteAndRemoveSeparated() {
        show(state())
        val paste = rule.onNodeWithTag(PasteKeyTag).performScrollTo()
        paste.assertHeightIsAtLeast(48.dp)
        val remove = rule.onNodeWithTag(RemoveKeyTag).performScrollTo()
        remove.assertHeightIsAtLeast(48.dp)
        val gap = remove.getBoundsInRoot().top - paste.getBoundsInRoot().bottom
        assertTrue("gap $gap", gap >= 16.dp - 0.5.dp)
    }

    @Test
    fun fitsAtDoubleFontScale() {
        show(state(), fontScale = 2f)
        val root = rule.onRoot().getBoundsInRoot()
        for (tag in listOf(PasteKeyTag, RemoveKeyTag, TestConnectionTag, ClearHistoryTag)) {
            val node = rule.onNodeWithTag(tag).performScrollTo()
            node.assertHeightIsAtLeast(48.dp)
            val b = node.getBoundsInRoot()
            assertTrue("$tag within the width", b.left >= root.left && b.right <= root.right)
        }
    }
}
