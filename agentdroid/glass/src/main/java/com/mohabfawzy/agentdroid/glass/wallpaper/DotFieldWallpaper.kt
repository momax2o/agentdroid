package com.mohabfawzy.agentdroid.glass.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DotFieldWallpaper {
    /**
     * Renders the Dot field at the display's real size and sets it as the
     * home screen wallpaper (the lock screen is left alone). Blocking: call it
     * off the main thread, or use [applyInBackground]. Never throws.
     */
    fun apply(context: Context): Result<Unit> = runCatching {
        val (width, height) = realDisplaySize(context)
        val density = context.resources.displayMetrics.density
        val pixels = DotField.renderPixels(width, height, density)
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        try {
            WallpaperManager.getInstance(context)
                .setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
        } finally {
            bitmap.recycle()
        }
        Unit
    }

    /** [apply] on `Dispatchers.Default`. */
    suspend fun applyInBackground(context: Context): Result<Unit> =
        withContext(Dispatchers.Default) { apply(context) }

    private fun realDisplaySize(context: Context): Pair<Int, Int> {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }
}
