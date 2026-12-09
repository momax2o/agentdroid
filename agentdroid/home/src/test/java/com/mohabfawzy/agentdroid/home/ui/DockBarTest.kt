package com.mohabfawzy.agentdroid.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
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

    /** With a break-out orb the orb cell is a square the orb's size, the slots keep 48dp, and the dock grows by the rise. */
    @Test
    fun breakoutOrbCellIsSquareAndSlotsKeepTheirTargets() {
        val cells = DockLayout.arrange(dockSize = 4, aiEnabled = true)
        rule.setContent {
            GlassTheme(reduceMotion = true) {
                Box(Modifier.width(360.dp)) {
                    DockBar(
                        cells = cells,
                        slot = { position -> Box(Modifier.size(40.dp).testTag("slot_$position")) },
                        orb = { Box(Modifier.fillMaxSize().testTag("orb")) },
                        breakout = OrbBreakout(maxDiameter = 96.dp, maxRise = 32.dp),
                    )
                }
            }
        }
        val orb = rule.onNodeWithTag("${DockBarCellTag}_2").getBoundsInRoot()
        assertEquals(96f, orb.width.value, 0.6f)
        assertEquals(96f, orb.height.value, 0.6f)
        val glass = rule.onNodeWithTag(DockBarGlassTag).getBoundsInRoot()
        assertEquals(32f, glass.top.value - orb.top.value, 0.6f)
        for (index in listOf(0, 1, 3, 4)) {
            val width = rule.onNodeWithTag("${DockBarCellTag}_$index").getBoundsInRoot().width
            assertTrue("cell $index is $width wide", width >= 48.dp)
        }
        // The nearest slot icon sits 4dp inside its cell: 6dp notch gap + 8dp clear glass need 10dp of cell between.
        for (index in listOf(1, 3)) {
            val cell = rule.onNodeWithTag("${DockBarCellTag}_$index").getBoundsInRoot()
            val gap = if (index < 2) orb.left.value - cell.right.value else cell.left.value - orb.right.value
            assertTrue("gap $gap between the orb and slot $index", gap >= 10f - 0.6f)
        }
        // The orb cell sits in the middle of the bar: 10dp margin and 6dp padding either side.
        assertEquals(360f / 2f, orb.left.value + orb.width.value / 2f, 1f)
    }

    @Test
    fun geometryShrinksTheOrbBeforeTheSlots() {
        val density = androidx.compose.ui.unit.Density(1f)
        val b = OrbBreakout(maxDiameter = 96.dp, maxRise = 32.dp)
        val roomy = orbGeometry(340f, density, slotCount = 4, cellsBefore = 2, breakout = b)
        assertEquals(96f, roomy.diameter, 0.01f)
        assertEquals(32f, roomy.rise, 0.01f)
        assertEquals(16f, roomy.centerY, 0.01f)
        assertEquals(54f, roomy.notchRadius, 0.01f)
        val tight = orbGeometry(340f, density, slotCount = 5, cellsBefore = 3, breakout = b)
        assertTrue("orb ${tight.diameter}", tight.diameter < 96f)
        assertTrue("slot ${tight.slotWidth}", tight.slotWidth >= 48f)
        // Landscape: a 64dp orb rises at most 12dp.
        val land = orbGeometry(900f, density, 4, 2, OrbBreakout(maxDiameter = 64.dp, maxRise = 12.dp))
        assertEquals(64f, land.diameter, 0.01f)
        assertEquals(12f, land.rise, 0.01f)
    }
}
