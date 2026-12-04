package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.mohabfawzy.agentdroid.glass.theme.GlassTheme
import com.mohabfawzy.agentdroid.home.layout.DockCell
import com.mohabfawzy.agentdroid.home.layout.DockLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric's default screen is 320dp wide; the dock is checked on a 360dp phone.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class DockBarTest {
    @get:Rule
    val rule = createComposeRule()

    /** Five slots and the orb on a 360dp phone: every cell still takes a 48dp target. */
    @Test
    fun cellsAtLeast48dp() {
        val cells = DockLayout.arrange(dockSize = 5, aiEnabled = true)
        assertEquals(6, cells.size)
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.width(360.dp)) {
                    DockBar(
                        cells = cells,
                        slot = { position -> Box(Modifier.testTag("slot_$position")) },
                        orb = { Box(Modifier.testTag("orb")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        for (index in cells.indices) {
            val width = rule.onNodeWithTag("${DockBarCellTag}_$index").getBoundsInRoot().width
            assertTrue("cell $index is $width wide", width >= 48.dp)
        }
        // Cell width = (width - 32dp) / cells: the dock's margins and padding take 32dp.
        // Weights hand out whole pixels, so allow one pixel (1dp at this density).
        val first = rule.onNodeWithTag("${DockBarCellTag}_0").getBoundsInRoot().width
        assertEquals((360f - 32f) / 6f, first.value, 1f)
    }

    /** The orb sits in the orb cell and each slot gets its own position. */
    @Test
    fun cellsHostTheirSlotOrOrb() {
        val cells = DockLayout.arrange(dockSize = 4, aiEnabled = true)
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.width(360.dp)) {
                    DockBar(
                        cells = cells,
                        slot = { position -> Box(Modifier.size(40.dp).testTag("slot_$position")) },
                        orb = { Box(Modifier.size(40.dp).testTag("orb")) },
                    )
                }
            }
        }
        val orbCell = rule.onNodeWithTag("${DockBarCellTag}_2").getBoundsInRoot()
        val orb = rule.onNodeWithTag("orb").getBoundsInRoot()
        assertTrue(orb.left >= orbCell.left && orb.right <= orbCell.right)
        cells.filterIsInstance<DockCell.Slot>().forEach {
            rule.onNodeWithTag("slot_${it.position}").getBoundsInRoot()
        }
    }
}
