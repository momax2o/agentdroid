package com.mohabfawzy.agentdroid.home.importer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.importer.ui.ImportCallbacks
import com.mohabfawzy.agentdroid.home.importer.ui.ImportCancelTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportConfirmTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportConsentTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportNoKeyTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportOpenSettingsTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportPickTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportRemoveTagPrefix
import com.mohabfawzy.agentdroid.home.importer.ui.ImportScreen
import com.mohabfawzy.agentdroid.home.importer.ui.ImportSendTag
import com.mohabfawzy.agentdroid.home.importer.ui.ImportUndoTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class ImportScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private fun show(state: ImportUiState, callbacks: ImportCallbacks = ImportCallbacks()) {
        rule.setContent { GlassTheme(reduceMotion = true) { ImportScreen(state, callbacks) } }
    }

    private fun report(
        imageCount: Int = 3,
        dockRead: Boolean = true,
        dockItems: Int = 4,
        unmatched: List<Unmatched> = emptyList(),
        unreadable: List<Unreadable> = emptyList(),
        unsupported: List<Unsupported> = emptyList(),
        changes: List<ImportChange> = emptyList(),
        matched: List<MatchedApp> = emptyList(),
        hasChanges: Boolean = true,
    ) = ImportPlan(
        settings = HomeSettings(),
        layout = HomeLayout(),
        report = ImportReport(
            imageCount = imageCount,
            dockRead = dockRead,
            imported = ImportedCounts(pages = 2, apps = 17, dockItems = dockItems, folders = 0),
            matched = matched,
            changes = changes,
            unreadable = unreadable,
            unmatched = unmatched,
            unsupported = unsupported,
        ),
        hasChanges = hasChanges,
    )

    // No key ---------------------------------------------------------------------------

    @Test
    fun withNoKeyTheScreenSaysToAddOneAndOffersNoPicker() {
        var opened = 0
        show(ImportUiState.NeedsKey, ImportCallbacks(onOpenClaudeSettings = { opened++ }))

        rule.onNodeWithTag(ImportNoKeyTag).assertIsDisplayed()
        rule.onNodeWithText("Add your Claude API key to start.").assertIsDisplayed()
        rule.onNodeWithTag(ImportPickTag).assertDoesNotExist()
        rule.onNodeWithTag(ImportOpenSettingsTag).performClick()
        assertEquals(1, opened)
    }

    // Intro and consent ----------------------------------------------------------------

    @Test
    fun theIntroSaysPickingSendsNothingAndPickIsOnlyAPick() {
        var picked = 0
        var sent = 0
        show(ImportUiState.Intro, ImportCallbacks(onPick = { picked++ }, onSend = { sent++ }))

        rule.onNodeWithText("Picking them sends nothing.", substring = true).assertIsDisplayed()
        rule.onNodeWithTag(ImportPickTag).performClick()
        assertEquals(1, picked)
        assertEquals(0, sent)
        rule.onNodeWithTag(ImportSendTag).assertDoesNotExist()
    }

    @Test
    fun theConsentScreenSaysImagesGoToClaudeAndNothingHasBeenSentYet() {
        show(ImportUiState.Consent(listOf(PickedImage(1, null), PickedImage(2, null))))

        rule.onNodeWithTag(ImportConsentTag).assertIsDisplayed()
        rule.onNodeWithText("sent to Claude", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Nothing has been sent yet.").assertIsDisplayed()
        rule.onNodeWithText("2 screenshots picked").assertIsDisplayed()
    }

    @Test
    fun sendIsTheOnlyThingThatSendsAndAScreenshotCanBeRemoved() {
        var sent = 0
        val removed = mutableListOf<Int>()
        var cancelled = 0
        show(
            ImportUiState.Consent(listOf(PickedImage(7, null), PickedImage(8, null))),
            ImportCallbacks(onSend = { sent++ }, onRemove = { removed += it }, onCancel = { cancelled++ }),
        )

        rule.onNodeWithTag(ImportRemoveTagPrefix + 8).performClick()
        assertEquals(listOf(8), removed)
        assertEquals(0, sent)
        rule.onNodeWithTag(ImportCancelTag).performClick()
        assertEquals(1, cancelled)
        assertEquals(0, sent)
        rule.onNodeWithTag(ImportSendTag).performClick()
        assertEquals(1, sent)
    }

    @Test
    fun sendIsOffWhenEveryScreenshotWasRemoved() {
        show(ImportUiState.Consent(emptyList()))
        rule.onNodeWithTag(ImportSendTag).assertIsNotEnabled()
    }

    // Report ---------------------------------------------------------------------------

    @Test
    fun theReportNamesTheMethodWhatWasSentAndThatNothingHasChanged() {
        show(ImportUiState.Report(report(imageCount = 3)))

        rule.onNodeWithText("Read by Claude from 3 screenshots you picked.").assertIsDisplayed()
        rule.onNodeWithText("3 images were sent to Claude", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Nothing has changed yet.").assertIsDisplayed()
    }

    @Test
    fun theReportListsUnmatchedUnreadableAndUnsupportedItems() {
        show(
            ImportUiState.Report(
                report(
                    unmatched = listOf(
                        Unmatched("Zorblax", UnmatchedReason.NotInstalled, Place(page = 2)),
                        Unmatched("Mail", UnmatchedReason.Ambiguous, Place(page = 1)),
                    ),
                    unreadable = listOf(Unreadable.Folder("Work", 1), Unreadable.Icon(1, 2, 3)),
                    unsupported = listOf(Unsupported("Call Mum", DetectedKind.Shortcut, 1)),
                    changes = listOf(ImportChange.WidgetNotAdded("Clock", 1, 4, 2)),
                ),
            ),
        )

        rule.onNodeWithText("Zorblax is not installed (page 2)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Mail matches more than one installed app (page 1)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Folder Work (page 1): its contents were not shown, so it was not created", substring = true)
            .performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("An icon on page 1, row 3, column 4 had no readable name").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Shortcut Call Mum (page 1)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("A widget (Clock, 4 by 2 cells) was on page 1.", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anUnreadDockIsSaidToBeUnreadAndNeverShownAsAnImportedCount() {
        show(ImportUiState.Report(report(dockRead = false, dockItems = 0)))

        rule.onNodeWithText("Dock: not read from your screenshots", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Dock: 0 items").assertDoesNotExist()
    }

    @Test
    fun aGuessedMatchIsFlaggedAsAGuess() {
        show(ImportUiState.Report(report(matched = listOf(MatchedApp("Whatsap", "WhatsApp", "k", approximate = true)))))
        rule.onNodeWithText("Whatsap looks like WhatsApp (a guess: check it)").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun confirmAndCancelAreOnTheReportAndOnlyConfirmApplies() {
        var confirmed = 0
        var cancelled = 0
        show(ImportUiState.Report(report()), ImportCallbacks(onConfirm = { confirmed++ }, onCancel = { cancelled++ }))

        rule.onNodeWithTag(ImportCancelTag).performScrollTo().performClick()
        assertEquals(0, confirmed)
        assertEquals(1, cancelled)
        rule.onNodeWithTag(ImportConfirmTag).performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun withNothingReadConfirmIsOffAndTheReportSaysWhy() {
        show(ImportUiState.Report(report(hasChanges = false)))

        rule.onNodeWithText("Nothing usable was read", substring = true).assertIsDisplayed()
        rule.onNodeWithTag(ImportConfirmTag).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun afterApplyingTheReportOffersUndoNotConfirm() {
        var undone = 0
        show(ImportUiState.Applied(report()), ImportCallbacks(onUndo = { undone++ }))

        rule.onNodeWithText("Undo puts the old one back.", substring = true).assertIsDisplayed()
        rule.onNodeWithTag(ImportConfirmTag).assertDoesNotExist()
        rule.onNodeWithTag(ImportUndoTag).performScrollTo().performClick()
        assertEquals(1, undone)
    }
}
