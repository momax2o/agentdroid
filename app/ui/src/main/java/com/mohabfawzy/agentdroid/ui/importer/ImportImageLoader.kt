package com.mohabfawzy.agentdroid.ui.importer

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import com.mohabfawzy.agentdroid.data.ImportImage
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The size [width] x [height] shrunk so its longer side is at most [max]; never enlarged. */
internal fun scaledSize(width: Int, height: Int, max: Int): Pair<Int, Int> {
    val longest = maxOf(width, height)
    if (longest <= max) return width to height
    val factor = max.toDouble() / longest
    return maxOf(1, (width * factor).toInt()) to maxOf(1, (height * factor).toInt())
}

/**
 * Reads a picked screenshot into memory, shrunk to a size Claude reads well and re-encoded, which also
 * drops any metadata. Nothing is written to storage and nothing is logged. Null when it cannot be read.
 */
internal object ImportImageLoader {
    private const val MAX_SIDE = 1568
    private const val THUMB_SIDE = 192
    private const val JPEG_QUALITY = 85

    suspend fun load(resolver: ContentResolver, uri: Uri): HomeImportController.Picked? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            val (w, h) = scaledSize(bounds.outWidth, bounds.outHeight, MAX_SIDE)
            val options = BitmapFactory.Options().apply {
                inSampleSize = generateSequence(1) { it * 2 }.takeWhile { bounds.outWidth / (it * 2) >= w }.last()
            }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@withContext null
            val sized = if (decoded.width != w || decoded.height != h) Bitmap.createScaledBitmap(decoded, w, h, true) else decoded
            val out = ByteArrayOutputStream()
            sized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            val (tw, th) = scaledSize(w, h, THUMB_SIDE)
            val thumb = Bitmap.createScaledBitmap(sized, tw, th, true)
            HomeImportController.Picked(ImportImage("image/jpeg", out.toByteArray()), thumb.asImageBitmap())
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}
