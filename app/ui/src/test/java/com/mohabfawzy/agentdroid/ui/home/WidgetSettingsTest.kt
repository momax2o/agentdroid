package com.mohabfawzy.agentdroid.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.StackChromeDp
import de.mm20.launcher2.widgets.MusicWidget
import de.mm20.launcher2.widgets.WeatherWidget
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class WidgetSettingsTest {
    @get:Rule
    val rule = createComposeRule()

    private var settings = 0

    private fun showMenu() {
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                StackMenu(
                    options = StackMenuOptions(
                        canMoveLeft = false, canMoveRight = false,
                        showVertical = false, canMoveUp = false, canMoveDown = false,
                    ),
                    actions = StackMenuActions(
                        onAdd = {}, onMoveLeft = {}, onMoveRight = {}, onMoveUp = {}, onMoveDown = {},
                        onSettings = { settings++ },
                        onRemoveWidget = {}, onRemoveStack = {},
                    ),
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun theStackMenuOffersTheWidgetsOwnSettings() {
        showMenu()
        rule.onNodeWithTag(StackMenuTagPrefix + "settings").assertIsDisplayed().performClick()
        assertEquals(1, settings)
    }

    @Test
    fun aStackNeverAddsMoreThanTheChromeTheGridReserves() {
        val widgetDp = 100
        val two = listOf(WeatherWidget(UUID.randomUUID()), MusicWidget(UUID.randomUUID()))
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                WidgetStackContent(widgets = two, editMode = false, modifier = Modifier.testTag("stack")) {
                    Box(Modifier.fillMaxWidth().height(widgetDp.dp))
                }
            }
        }
        val total = rule.onNodeWithTag("stack").getBoundsInRoot().height.value
        assertTrue("$total should fit in $widgetDp + $StackChromeDp", total <= widgetDp + StackChromeDp)
        assertTrue("and use most of it", total >= widgetDp + StackChromeDp - 1f)
    }
}
