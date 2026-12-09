package com.mohabfawzy.agentdroid.ui.artifacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.PinnedArtifact
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.Flow

/** A saved picture of an artifact page, and when it was taken. */
data class Snapshot(val bitmap: ImageBitmap, val at: Long)

/**
 * PNG pictures of each pinned artifact's last live page, kept so the page can show something at once
 * and while offline. They live in `noBackupFilesDir`, so they never reach a backup. Each picture is at
 * most [MaxWidth] pixels wide; its time is the file's modified time.
 */
class ArtifactSnapshots(private val dir: File) {

    /** Saves [bitmap] for [id], scaled down when it is wider than [MaxWidth]. */
    fun save(id: String, bitmap: Bitmap, at: Long) {
        val picture = if (bitmap.width > MaxWidth) {
            val height = (bitmap.height.toLong() * MaxWidth / bitmap.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, MaxWidth, height, true)
        } else {
            bitmap
        }
        dir.mkdirs()
        val file = fileFor(id)
        val tmp = File(dir, file.name + ".tmp")
        FileOutputStream(tmp).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            return
        }
        file.setLastModified(at)
    }

    /** The saved picture for [id] with its time, or null when there is none or it cannot be read. */
    fun load(id: String): Snapshot? {
        val file = fileFor(id)
        if (!file.isFile) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        return Snapshot(bitmap.asImageBitmap(), file.lastModified())
    }

    /** Removes the picture for [id], if any. */
    fun delete(id: String) {
        fileFor(id).delete()
    }

    private fun fileFor(id: String): File = File(dir, id.replace(UnsafeName, "_") + ".png")

    companion object {
        /** Widest a saved picture may be, in pixels. */
        const val MaxWidth = 1080

        private val UnsafeName = Regex("[^A-Za-z0-9_-]")

        /** The folder under `noBackupFilesDir` that holds the pictures. */
        fun dirFor(context: Context): File = File(context.noBackupFilesDir, "artifact_snapshots")
    }
}

/**
 * Pinned-artifact source that also forgets an artifact's picture when it is unpinned. Everything else
 * is delegated to [delegate].
 */
class SnapshotClearingArtifactSource(
    private val delegate: ArtifactSource,
    private val snapshots: ArtifactSnapshots,
) : ArtifactSource {
    override val pinned: Flow<List<PinnedArtifact>> get() = delegate.pinned
    override val canPin: Boolean get() = delegate.canPin

    override suspend fun unpin(id: String) {
        delegate.unpin(id)
        snapshots.delete(id)
    }
}
