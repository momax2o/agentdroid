package de.mm20.launcher2.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable

/**
 * Whether a layer makes a sensible monochrome silhouette when it is tinted to one colour.
 *
 * A glyph covers part of the canvas. A layer that is opaque almost everywhere (a full-bleed
 * square or circle, a legacy icon with its own background) tints to a flat blob, and a layer
 * that draws nothing tints to nothing. Both are wrong for a themed icon, so callers fall back to
 * the app's real icon for them.
 */
object SilhouetteCheck {
    const val MIN_COVERAGE = 0.02f
    const val MAX_COVERAGE = 0.80f
    private const val SAMPLE = 48
    private const val OPAQUE = 128

    /** Fraction of pixels (0..1) whose alpha is at least half. */
    fun coverage(alphas: IntArray): Float {
        if (alphas.isEmpty()) return 0f
        return alphas.count { it >= OPAQUE } / alphas.size.toFloat()
    }

    fun isSilhouette(alphas: IntArray): Boolean = coverage(alphas) in MIN_COVERAGE..MAX_COVERAGE

    fun isSilhouette(drawable: Drawable): Boolean = try {
        val bitmap = Bitmap.createBitmap(SAMPLE, SAMPLE, Bitmap.Config.ARGB_8888)
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        copy.setBounds(0, 0, SAMPLE, SAMPLE)
        copy.draw(Canvas(bitmap))
        val pixels = IntArray(SAMPLE * SAMPLE)
        bitmap.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        bitmap.recycle()
        isSilhouette(IntArray(pixels.size) { pixels[it] ushr 24 })
    } catch (e: Exception) {
        // If we cannot tell, keep the real icon rather than risk a blank one.
        false
    }
}
