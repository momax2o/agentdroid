package com.mohabfawzy.agentdroid.home.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class DockLayoutTest {
    private fun s(p: Int) = DockCell.Slot(p)

    @Test
    fun fourSlotsWithOrb() {
        assertEquals(listOf(s(0), s(1), DockCell.Orb, s(2), s(3)), DockLayout.arrange(4, aiEnabled = true))
    }

    @Test
    fun fiveSlotsWithOrb() {
        assertEquals(
            listOf(s(0), s(1), s(2), DockCell.Orb, s(3), s(4)),
            DockLayout.arrange(5, aiEnabled = true),
        )
    }

    @Test
    fun fourSlotsWithoutOrbTheOrbSlotBecomesSlotFour() {
        assertEquals(listOf(s(0), s(1), s(4), s(2), s(3)), DockLayout.arrange(4, aiEnabled = false))
    }

    @Test
    fun fiveSlotsWithoutOrbTheOrbSlotBecomesSlotFive() {
        assertEquals(
            listOf(s(0), s(1), s(2), s(5), s(3), s(4)),
            DockLayout.arrange(5, aiEnabled = false),
        )
    }
}
