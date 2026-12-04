package com.mohabfawzy.agentdroid.glass.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class GlassThemeTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun providesDefaultTokens() {
        var colors: GlassColors? = null
        var shapes: GlassShapes? = null
        var spacing: GlassSpacing? = null
        var type: GlassTypography? = null
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                colors = GlassTheme.colors
                shapes = GlassTheme.shapes
                spacing = GlassTheme.spacing
                type = GlassTheme.typography
            }
        }
        rule.waitForIdle()
        assertEquals(DefaultGlassColors, colors)
        assertEquals(GlassFonts.doto, type!!.clock.fontFamily)
        assertEquals(androidx.compose.ui.unit.Dp(48f), spacing!!.touchTarget)
        assertEquals(androidx.compose.ui.unit.Dp(8f), spacing!!.grid)
        assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(22.dpValue), shapes!!.card)
    }

    @Test
    fun reduceMotionFlowsThrough() {
        var seen: Boolean? = null
        rule.setContent {
            GlassTheme(reduceMotion = true, arabic = false) { seen = GlassTheme.reduceMotion }
        }
        rule.waitForIdle()
        assertEquals(true, seen)
    }

    @Test
    fun reduceMotionOffFlowsThrough() {
        var seen: Boolean? = null
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) { seen = GlassTheme.reduceMotion }
        }
        rule.waitForIdle()
        assertEquals(false, seen)
    }

    @Test
    fun materialThemeBridgeIsApplied() {
        var primary: androidx.compose.ui.graphics.Color? = null
        var family: androidx.compose.ui.text.font.FontFamily? = null
        rule.setContent {
            GlassMaterialTheme(reduceMotion = false, arabic = false) {
                primary = MaterialTheme.colorScheme.primary
                family = MaterialTheme.typography.bodyLarge.fontFamily
            }
        }
        rule.waitForIdle()
        assertEquals(glassColorScheme().primary, primary)
        assertEquals(GlassFonts.hostGrotesk, family)
    }

    @Test
    fun arabicLocaleSelectsPlex() {
        assertTrue(isArabic(Locale.forLanguageTag("ar-EG")))
        assertTrue(isArabic(Locale.forLanguageTag("fa")))
        assertTrue(isArabic(Locale.forLanguageTag("ur")))
        assertFalse(isArabic(Locale.US))
        var family: androidx.compose.ui.text.font.FontFamily? = null
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = true) {
                family = GlassTheme.typography.pageTitle.fontFamily
            }
        }
        rule.waitForIdle()
        assertEquals(GlassFonts.plexArabic, family)
    }

    @Test
    fun systemReduceMotionReadsAnimatorScale() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = context.contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        var result: Boolean? = null
        rule.setContent { Probe { result = it } }
        rule.waitForIdle()
        assertEquals(true, result)
    }

    @Test
    fun systemReduceMotionDefaultsToFalse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        var result: Boolean? = null
        rule.setContent { Probe { result = it } }
        rule.waitForIdle()
        assertEquals(false, result)
    }

    @Composable
    private fun Probe(report: (Boolean) -> Unit) {
        report(rememberSystemReduceMotion())
    }

    private val Int.dpValue get() = androidx.compose.ui.unit.Dp(this.toFloat())
}
