package com.mohabfawzy.agentdroid.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mohabfawzy.agentdroid.glass.theme.DefaultGlassColors
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.ui.launcher.scaffold.SecondaryPageFrame
import de.mm20.launcher2.ui.launcher.scaffold.secondaryPageSheetColors
import de.mm20.launcher2.ui.launcher.scaffold.withoutTopInset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Task 7a: the secondary page's Glass sheet. The pure part (which colours the
 * sheet uses at a given progress, and whether there is a sheet at all) and the
 * frame that adds the Close handle are tested here. `SecondaryPage` itself is
 * not composed: it always composes `SearchComponent`, whose content needs
 * `SearchVM`, which needs Koin.
 */
@RunWith(RobolectricTestRunner::class)
class SearchSheetGlassTest {
    @get:Rule
    val rule = createComposeRule()

    private val colors = DefaultGlassColors

    @Test
    fun sheetAlphaScalesWithProgress() {
        val half = secondaryPageSheetColors(colors, progress = 0.5f, drawBackground = true)
        assertNotNull(half)
        half!!
        // A Color stores alpha in 8 bits, so allow one step of 1/255.
        val step = 1f / 255f
        assertEquals(colors.sheetTop.alpha * 0.5f, half.sheetTop.alpha, step)
        assertEquals(colors.sheetBottom.alpha * 0.5f, half.sheetBottom.alpha, step)
        assertEquals(colors.sheetHighlight.alpha * 0.5f, half.sheetHighlight.alpha, step)
        // Only the alpha changes: the grey stays the same grey.
        assertEquals(colors.sheetTop.red, half.sheetTop.red, 0.001f)
        assertEquals(colors.sheetBottom.blue, half.sheetBottom.blue, 0.001f)
        // Every other token is untouched.
        assertEquals(colors.handle, half.handle)
        assertEquals(colors.textPrimary, half.textPrimary)
    }

    @Test
    fun sheetIsInvisibleAtProgressZero() {
        val zero = secondaryPageSheetColors(colors, progress = 0f, drawBackground = true)!!
        assertEquals(0f, zero.sheetTop.alpha, 0f)
        assertEquals(0f, zero.sheetBottom.alpha, 0f)
        assertEquals(0f, zero.sheetHighlight.alpha, 0f)
    }

    @Test
    fun sheetIsFullAtProgressOne() {
        val one = secondaryPageSheetColors(colors, progress = 1f, drawBackground = true)
        assertEquals(colors, one)
    }

    @Test
    fun progressOutsideZeroToOneIsClamped() {
        assertEquals(colors, secondaryPageSheetColors(colors, progress = 1.3f, drawBackground = true))
        val below = secondaryPageSheetColors(colors, progress = -0.2f, drawBackground = true)!!
        assertEquals(0f, below.sheetTop.alpha, 0f)
    }

    @Test
    fun noSheetWhenComponentDrawsNoBackground() {
        assertNull(secondaryPageSheetColors(colors, progress = 0f, drawBackground = false))
        assertNull(secondaryPageSheetColors(colors, progress = 0.5f, drawBackground = false))
        assertNull(secondaryPageSheetColors(colors, progress = 1f, drawBackground = false))
    }

    @Test
    fun statusBarInsetIsTakenOffTheTopOnly() {
        val insets = PaddingValues(start = 3.dp, top = 24.dp + 64.dp, end = 5.dp, bottom = 48.dp)
        val ltr = insets.withoutTopInset(24.dp, LayoutDirection.Ltr)
        assertEquals(64.dp, ltr.calculateTopPadding())
        assertEquals(48.dp, ltr.calculateBottomPadding())
        assertEquals(3.dp, ltr.calculateStartPadding(LayoutDirection.Ltr))
        assertEquals(5.dp, ltr.calculateEndPadding(LayoutDirection.Ltr))
        // RTL keeps start and end where they were.
        val rtl = insets.withoutTopInset(24.dp, LayoutDirection.Rtl)
        assertEquals(3.dp, rtl.calculateStartPadding(LayoutDirection.Rtl))
        assertEquals(5.dp, rtl.calculateEndPadding(LayoutDirection.Rtl))
        // Never negative.
        assertEquals(0.dp, PaddingValues(top = 10.dp).withoutTopInset(24.dp, LayoutDirection.Ltr).calculateTopPadding())
    }

    @Test
    fun frameWithSheetHasCloseHandle() {
        var dismissed = 0
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                SecondaryPageFrame(
                    sheet = true,
                    modifier = Modifier,
                    onDismissRequest = { dismissed++ },
                ) { m -> Box(m) { Text("page") } }
            }
        }
        rule.onNodeWithText("page").assertExists()
        rule.onNodeWithContentDescription("Close").assertExists()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun frameWithoutSheetHasNoHandle() {
        rule.setContent {
            GlassTheme(reduceMotion = false, arabic = false) {
                SecondaryPageFrame(
                    sheet = false,
                    modifier = Modifier,
                    onDismissRequest = {},
                ) { m -> Box(m) { Text("page") } }
            }
        }
        rule.onNodeWithText("page").assertExists()
        rule.onNodeWithContentDescription("Close").assertDoesNotExist()
    }
}
