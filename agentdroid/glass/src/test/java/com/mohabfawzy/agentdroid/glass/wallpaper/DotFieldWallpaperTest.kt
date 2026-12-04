package com.mohabfawzy.agentdroid.glass.wallpaper

import android.app.WallpaperManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DotFieldWallpaperTest {
    @Test
    fun applySetsHomeWallpaper() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = runBlocking { DotFieldWallpaper.apply(context) }
        assertTrue("apply failed: ${result.exceptionOrNull()}", result.isSuccess)
        val shadow = shadowOf(WallpaperManager.getInstance(context))
        assertTrue("system wallpaper bitmap must be set", shadow.getBitmap(WallpaperManager.FLAG_SYSTEM) != null)
        assertNull("lock wallpaper must be untouched", shadow.getBitmap(WallpaperManager.FLAG_LOCK))
    }
}
