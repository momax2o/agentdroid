package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtifactSnapshotsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun snapshots() = ArtifactSnapshots(temp.root.resolve("snapshots"))

    private fun bitmap(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    @Test
    fun savedSnapshotLoadsWithItsTime() {
        val snapshots = snapshots()
        val at = 1_700_000_000_000L
        snapshots.save("a1", bitmap(40, 30), at)

        val loaded = snapshots.load("a1")

        assertTrue(loaded != null)
        assertEquals(at, loaded!!.at)
        assertEquals(40, loaded.bitmap.width)
    }

    @Test
    fun aMissingSnapshotLoadsAsNull() {
        assertNull(snapshots().load("never-saved"))
    }

    @Test
    fun deleteRemovesTheSnapshot() {
        val snapshots = snapshots()
        snapshots.save("a1", bitmap(8, 8), 1_700_000_000_000L)
        snapshots.delete("a1")
        assertNull(snapshots.load("a1"))
    }

    @Test
    fun largeSnapshotsAreScaledToAtMost1080Wide() {
        val snapshots = snapshots()
        snapshots.save("wide", bitmap(2160, 200), 1_700_000_000_000L)
        assertEquals(1080, snapshots.load("wide")!!.bitmap.width)
    }

    @Test
    fun snapshotsLiveInNoBackupDir() {
        val dir = ArtifactSnapshots.dirFor(context)
        assertEquals(context.noBackupFilesDir, dir.parentFile)
        assertEquals("artifact_snapshots", dir.name)
    }

    @Test
    fun unpinDeletesTheSnapshot() {
        val snapshots = snapshots()
        snapshots.save("a1", bitmap(8, 8), 1_700_000_000_000L)
        val delegate = RecordingSource()
        val source = SnapshotClearingArtifactSource(delegate, snapshots)

        runBlocking { source.unpin("a1") }

        assertEquals(listOf("a1"), delegate.unpinned)
        assertNull(snapshots.load("a1"))
    }
}

private class RecordingSource : ArtifactSource {
    val unpinned = mutableListOf<String>()
    override val pinned: Flow<List<PinnedArtifact>> = flowOf(emptyList())
    override val canPin: Boolean = true
    override suspend fun unpin(id: String) {
        unpinned += id
    }
}
