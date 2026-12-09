package com.mohabfawzy.agentdroid.ui.importer

import com.mohabfawzy.agentdroid.ai.importer.HomeScreenshotReader
import com.mohabfawzy.agentdroid.ai.importer.ReadResult
import com.mohabfawzy.agentdroid.ai.model.AiError
import com.mohabfawzy.agentdroid.data.AgentdroidData
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.data.DetectedHome
import com.mohabfawzy.agentdroid.data.DetectedItem
import com.mohabfawzy.agentdroid.data.DetectedKind
import com.mohabfawzy.agentdroid.data.DetectedPage
import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import com.mohabfawzy.agentdroid.data.HomeSettings
import com.mohabfawzy.agentdroid.data.ImportImage
import com.mohabfawzy.agentdroid.home.importer.ImportUiState
import com.mohabfawzy.agentdroid.home.importer.InstalledApp
import com.mohabfawzy.agentdroid.ui.home.FakeAgentdroidStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake client: records what it is asked to read and answers from [result]. No network, no key. */
private class FakeReader(var result: ReadResult = ReadResult.Unreadable) : HomeScreenshotReader {
    val calls = mutableListOf<List<ImportImage>>()
    var gate: CompletableDeferred<Unit>? = null
    override suspend fun read(images: List<ImportImage>): ReadResult {
        calls += images
        gate?.await()
        return result
    }
}

class HomeImportControllerTest {
    private val installed = listOf(
        InstalledApp("app://com.google.maps:Main", "Maps"),
        InstalledApp("app://com.google.gm:Main", "Gmail"),
    )

    private val oldLayout = HomeLayout(
        dock = listOf(DockEntry(0, HomeItem.App("app://old:Main"))),
        grid = listOf(GridEntry("g1", 0, 0, 0, item = HomeItem.App("app://old2:Main"))),
        seeded = true,
    )
    private val oldSettings = HomeSettings(dockSize = 4)

    private fun read(label: String = "Maps") = ReadResult.Success(
        DetectedHome(
            pages = listOf(DetectedPage(4, 6, listOf(DetectedItem(DetectedKind.App, label, 0, 0)))),
            dock = null,
            folders = emptyList(),
            imageCount = 1,
        ),
    )

    private class Rig(
        val controller: HomeImportController,
        val prefs: AgentdroidPrefs,
        val reader: FakeReader,
        val keyPresent: BooleanArray,
    ) {
        val state get() = controller.state.value
        suspend fun layout() = prefs.layout.first()
        suspend fun settings() = prefs.settings.first()
    }

    private fun rig(hasKey: Boolean = true, result: ReadResult = ReadResult.Unreadable): Rig {
        val prefs = AgentdroidPrefs(FakeAgentdroidStore(AgentdroidData(settings = oldSettings, layout = oldLayout)))
        val reader = FakeReader(result)
        val key = booleanArrayOf(hasKey)
        val controller = HomeImportController(
            hasKey = { key[0] },
            reader = reader,
            installedApps = { installed },
            prefs = prefs,
            scope = CoroutineScope(Job() + Dispatchers.Unconfined),
            newId = { "new-id" },
        )
        controller.start()
        return Rig(controller, prefs, reader, key)
    }

    private fun picked(n: Int = 1) = List(n) { HomeImportController.Picked(ImportImage("image/jpeg", byteArrayOf(it.toByte())), null) }

    // Consent comes first ---------------------------------------------------------------

    @Test
    fun withNoKeyTheFlowAsksForOneAndNeverReads() {
        val rig = rig(hasKey = false)
        assertEquals(ImportUiState.NeedsKey, rig.state)

        rig.controller.onPicked(picked())
        rig.controller.send()

        assertEquals(ImportUiState.NeedsKey, rig.state)
        assertTrue(rig.reader.calls.isEmpty())
    }

    @Test
    fun pickingScreenshotsShowsTheConsentStepAndSendsNothing() {
        val rig = rig()
        rig.controller.onPicked(picked(2))

        assertTrue(rig.state is ImportUiState.Consent)
        assertEquals(2, (rig.state as ImportUiState.Consent).images.size)
        assertTrue("no request before consent", rig.reader.calls.isEmpty())
    }

    @Test
    fun sendDoesNothingUntilTheConsentStepIsOnScreen() {
        val rig = rig()
        rig.controller.send()
        assertEquals(ImportUiState.Intro, rig.state)
        assertTrue(rig.reader.calls.isEmpty())
    }

    @Test
    fun sendReadsExactlyThePickedImagesOnce() {
        val rig = rig(result = read())
        rig.controller.onPicked(picked(2))
        rig.controller.send()
        rig.controller.send()

        assertEquals(1, rig.reader.calls.size)
        assertEquals(2, rig.reader.calls.single().size)
    }

    @Test
    fun aSecondSendWhileReadingDoesNotSendAgain() {
        val rig = rig(result = read())
        rig.reader.gate = CompletableDeferred()
        rig.controller.onPicked(picked())
        rig.controller.send()
        assertEquals(ImportUiState.Reading, rig.state)
        rig.controller.send()

        assertEquals(1, rig.reader.calls.size)
        rig.reader.gate!!.complete(Unit)
        assertTrue(rig.state is ImportUiState.Report)
    }

    @Test
    fun aRemovedScreenshotIsNeverSentAndRemovingAllGoesBackToTheStart() {
        val rig = rig(result = read())
        rig.controller.onPicked(picked(2))
        val ids = (rig.state as ImportUiState.Consent).images.map { it.id }
        rig.controller.remove(ids[0])
        rig.controller.send()
        assertEquals(1, rig.reader.calls.single().size)

        val other = rig(result = read())
        other.controller.onPicked(picked(1))
        other.controller.remove((other.state as ImportUiState.Consent).images.single().id)
        assertEquals(ImportUiState.Intro, other.state)
    }

    // Nothing is written before Confirm -----------------------------------------------

    @Test
    fun theReportIsShownWithNothingWrittenYet() = runBlocking {
        val rig = rig(result = read())
        rig.controller.onPicked(picked())
        rig.controller.send()

        val state = rig.state as ImportUiState.Report
        assertTrue(state.plan.hasChanges)
        assertEquals(oldLayout, rig.layout())
        assertEquals(oldSettings, rig.settings())
        assertNull(rig.prefs.importUndo.first())
    }

    @Test
    fun cancelOnTheReportWritesNothingAndDropsTheImages() = runBlocking {
        val rig = rig(result = read())
        rig.controller.onPicked(picked())
        rig.controller.send()
        rig.controller.cancel()

        assertEquals(ImportUiState.Intro, rig.state)
        assertEquals(oldLayout, rig.layout())
        assertEquals(oldSettings, rig.settings())
        assertNull(rig.prefs.importUndo.first())
    }

    @Test
    fun confirmWritesThePlanAndUndoRestoresTheOldHomeExactly() = runBlocking {
        val rig = rig(result = read())
        rig.controller.onPicked(picked())
        rig.controller.send()
        val plan = (rig.state as ImportUiState.Report).plan

        rig.controller.confirm()
        assertTrue(rig.state is ImportUiState.Applied)
        assertEquals(plan.layout, rig.layout())
        assertEquals(plan.settings, rig.settings())

        rig.controller.undo()
        assertEquals(ImportUiState.Undone, rig.state)
        assertEquals(oldLayout, rig.layout())
        assertEquals(oldSettings, rig.settings())
    }

    @Test
    fun confirmDoesNothingWhenNothingUsableWasRead() = runBlocking {
        val rig = rig(result = read(label = "Zorblax"))
        rig.controller.onPicked(picked())
        rig.controller.send()

        val state = rig.state as ImportUiState.Report
        assertEquals(false, state.plan.hasChanges)
        rig.controller.confirm()

        assertTrue(rig.state is ImportUiState.Report)
        assertEquals(oldLayout, rig.layout())
    }

    @Test
    fun confirmOutsideTheReportDoesNothing() = runBlocking {
        val rig = rig(result = read())
        rig.controller.confirm()
        rig.controller.onPicked(picked())
        rig.controller.confirm()

        assertEquals(oldLayout, rig.layout())
        assertNull(rig.prefs.importUndo.first())
    }

    // Failures ---------------------------------------------------------------------------

    @Test
    fun aFailureWritesNothingAndRetryReturnsToConsentRatherThanResending() = runBlocking {
        val rig = rig(result = ReadResult.Failure(AiError.Offline))
        rig.controller.onPicked(picked())
        rig.controller.send()

        val failed = rig.state as ImportUiState.Failed
        assertTrue(failed.canRetry)
        assertEquals(oldLayout, rig.layout())

        rig.controller.retry()
        assertTrue(rig.state is ImportUiState.Consent)
        assertEquals(1, rig.reader.calls.size)
    }

    @Test
    fun aMissingKeyFailurePointsToTheClaudeSettings() {
        val rig = rig(result = ReadResult.Failure(AiError.NoKey))
        rig.controller.onPicked(picked())
        rig.controller.send()

        assertTrue((rig.state as ImportUiState.Failed).opensClaudeSettings)
    }

    @Test
    fun aReplyOutsideTheSchemaChangesNothing() = runBlocking {
        val rig = rig(result = ReadResult.Unreadable)
        rig.controller.onPicked(picked())
        rig.controller.send()

        assertEquals(ImportUiState.Unreadable, rig.state)
        assertEquals(oldLayout, rig.layout())
    }

    // The key ----------------------------------------------------------------------------

    @Test
    fun comingBackFromTheSettingsWithAKeyMovesOnToTheStart() {
        val rig = rig(hasKey = false)
        rig.keyPresent[0] = true
        rig.controller.refreshKey()
        assertEquals(ImportUiState.Intro, rig.state)
    }

    @Test
    fun backStepsOutOfTheConsentStepBeforeLeaving() {
        val rig = rig()
        assertEquals(false, rig.controller.back())
        rig.controller.onPicked(picked())
        assertEquals(true, rig.controller.back())
        assertEquals(ImportUiState.Intro, rig.state)
    }
}
