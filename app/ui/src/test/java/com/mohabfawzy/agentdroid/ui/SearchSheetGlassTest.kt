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
import com.mohabfawzy.agentdroid.glass.surface.SheetHandleHeight
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import de.mm20.launcher2.ui.launcher.scaffold.SecondaryPageFrame
import de.mm20.launcher2.ui.launcher.scaffold.secondaryPageComponentInsets
import de.mm20.launcher2.ui.launcher.scaffold.secondaryPageSheetAlpha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Task 7a: the secondary page's Glass sheet. The pure parts (the sheet's
 * draw-phase alpha at a given progress, and the insets a sheet or no-sheet
 * component receives) and the frame that adds the Close handle are tested here.
 * `SecondaryPage` itself is not composed: it always composes `SearchComponent`,
 * whose content needs `SearchVM`, which needs Koin.
 */
@RunWith(RobolectricTestRunner::class)
class SearchSheetGlassTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun sheetAlphaFollowsProgress() {
        assertEquals(0f, secondaryPageSheetAlpha(0f), 0f)
        assertEquals(0.5f, secondaryPageSheetAlpha(0.5f), 0f)
        assertEquals(1f, secondaryPageSheetAlpha(1f), 0f)
    }

    @Test
    fun sheetAlphaIsClampedToZeroToOne() {
        assertEquals(1f, secondaryPageSheetAlpha(1.3f), 0f)
        assertEquals(0f, secondaryPageSheetAlpha(-0.2f), 0f)
    }

    @Test
    fun handleHeightIs48dp() {
        assertEquals(48.dp, SheetHandleHeight)
    }

    @Test
    fun sheetComponentLosesStatusBarButKeepsRoomForTheHandle() {
        // Bottom search bar: the top is the status bar plus 8dp.
        val bottomBar = PaddingValues(start = 3.dp, top = 24.dp + 8.dp, end = 5.dp, bottom = 120.dp)
        val ltr = secondaryPageComponentInsets(bottomBar, 24.dp, sheet = true, LayoutDirection.Ltr)
        assertEquals(SheetHandleHeight, ltr.calculateTopPadding())
        assertEquals(120.dp, ltr.calculateBottomPadding())
        assertEquals(3.dp, ltr.calculateStartPadding(LayoutDirection.Ltr))
        assertEquals(5.dp, ltr.calculateEndPadding(LayoutDirection.Ltr))
        // RTL keeps start and end where they were.
        val rtl = secondaryPageComponentInsets(bottomBar, 24.dp, sheet = true, LayoutDirection.Rtl)
        assertEquals(3.dp, rtl.calculateStartPadding(LayoutDirection.Rtl))
        assertEquals(5.dp, rtl.calculateEndPadding(LayoutDirection.Rtl))
        // Top search bar: more than the handle is left once the status bar is off.
        val topBar = PaddingValues(top = 24.dp + 64.dp)
        assertEquals(
            64.dp,
            secondaryPageComponentInsets(topBar, 24.dp, sheet = true, LayoutDirection.Ltr).calculateTopPadding(),
        )
        // Nothing at the top at all: still the handle's height.
        assertEquals(
            SheetHandleHeight,
            secondaryPageComponentInsets(PaddingValues(), 24.dp, sheet = true, LayoutDirection.Ltr)
                .calculateTopPadding(),
        )
    }

    @Test
    fun noSheetComponentGetsItsInsetsUnchanged() {
        val insets = PaddingValues(start = 3.dp, top = 32.dp, end = 5.dp, bottom = 120.dp)
        assertSame(insets, secondaryPageComponentInsets(insets, 24.dp, sheet = false, LayoutDirection.Ltr))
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
