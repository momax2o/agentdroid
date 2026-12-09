package com.mohabfawzy.agentdroid.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohabfawzy.agentdroid.glass.theme.GlassFonts
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.settings.appearance.GlassAppearanceSection
import de.mm20.launcher2.ui.theme.LauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Task 8: Glass settings rows, category headers and the Dot field action. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsGlassTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun categoryTitleIsDotoLabel() {
        rule.setContent {
            LauncherTheme { PreferenceCategory("Search") {} }
        }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Search", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val style = results.single().layoutInput.style
        assertEquals(GlassFonts.doto, style.fontFamily)
        assertEquals(16.sp, style.fontSize)
    }

    @Test
    fun dotFieldRowAppliesAndReports() {
        var calls = 0
        rule.setContent {
            LauncherTheme {
                GlassAppearanceSection(onApplyDotField = { calls++; Result.success(Unit) })
            }
        }
        rule.onNodeWithText("Use Dot field wallpaper").performClick()
        rule.waitForIdle()
        assertEquals(1, calls)
        rule.onNodeWithText("Dot field wallpaper set").assertExists()
    }

    @Test
    fun dotFieldFailureIsReported() {
        rule.setContent {
            LauncherTheme {
                GlassAppearanceSection(onApplyDotField = { Result.failure(RuntimeException("x")) })
            }
        }
        rule.onNodeWithText("Use Dot field wallpaper").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Couldn't set the wallpaper. Try again.").assertExists()
    }

    @Test
    fun preferenceRowIsAtLeast56dp() {
        rule.setContent {
            LauncherTheme {
                Box(Modifier.width(320.dp).testTag("row")) {
                    Preference(title = { Text("Row") })
                }
            }
        }
        rule.onNodeWithTag("row").assertHeightIsAtLeast(56.dp)
    }
}
