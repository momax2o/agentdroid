package com.mohabfawzy.agentdroid.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassFonts
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.badges.BadgeIcon
import de.mm20.launcher2.ui.component.badgeColors
import de.mm20.launcher2.ui.component.hasNumberOrIsDot
import de.mm20.launcher2.ui.locals.LocalDarkTheme
import de.mm20.launcher2.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import de.mm20.launcher2.badges.Badge as BadgeData

/**
 * `LauncherTheme` must be Glass and must work without Koin: safe mode never
 * starts Koin, and every upstream screen sits under this theme.
 */
@RunWith(RobolectricTestRunner::class)
class GlassWiringTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun launcherThemeIsGlassWithoutKoin() {
        // Koin is not started anywhere in this test.
        assertEquals(null, GlobalContext.getOrNull())

        var primary: Color? = null
        var bodyFamily: Any? = null
        var dark: Boolean? = null
        var glassColors: GlassColors? = null
        rule.setContent {
            LauncherTheme {
                primary = MaterialTheme.colorScheme.primary
                bodyFamily = MaterialTheme.typography.bodyLarge.fontFamily
                dark = LocalDarkTheme.current
                glassColors = GlassTheme.colors
            }
        }
        rule.waitForIdle()

        assertNotNull("LauncherTheme never composed its content", primary)
        assertEquals(Color(0xFFF2F2F2), primary)
        assertEquals(GlassFonts.hostGrotesk, bodyFamily)
        assertEquals(true, dark)
        assertEquals(DefaultGlassColors, glassColors)
    }

    @Test
    fun badgeColoursAreNeverRed() {
        val neutral = DefaultGlassColors.textPrimary to DefaultGlassColors.onActionFill

        // A number badge and a plain dot are an app's notification count: white with black text, not red.
        val number = BadgeData(number = 3)
        assertTrue(number.hasNumberOrIsDot())
        assertEquals(neutral, badgeColors(number.hasNumberOrIsDot(), DefaultGlassColors))

        assertGrayscale("number container", neutral.first)
        assertNotEquals(DefaultGlassColors.needsYou, neutral.first)

        val dot = BadgeData()
        assertTrue(dot.hasNumberOrIsDot())
        assertEquals(neutral, badgeColors(dot.hasNumberOrIsDot(), DefaultGlassColors))

        // An icon badge is neutral: grey container, primary text colour.
        val icon = BadgeData(icon = BadgeIcon(android.R.drawable.ic_lock_lock))
        assertFalse(icon.hasNumberOrIsDot())
        val (iconContainer, iconContent) = badgeColors(icon.hasNumberOrIsDot(), DefaultGlassColors)
        assertGrayscale("icon container", iconContainer)
        assertEquals(Color(0xFF2A2A2B), iconContainer)
        assertEquals(DefaultGlassColors.textPrimary, iconContent)

        // A progress ring (a download) does not need you either: grey (F14).
        val progress = BadgeData(progress = 0.4f)
        assertFalse(progress.hasNumberOrIsDot())
        val (progressContainer, _) = badgeColors(progress.hasNumberOrIsDot(), DefaultGlassColors)
        assertGrayscale("progress container", progressContainer)
    }

    private fun assertGrayscale(name: String, color: Color) {
        val argb = color.toArgb()
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        assertTrue("$name is not grey: r=$r g=$g b=$b", spread <= 2)
    }
}
