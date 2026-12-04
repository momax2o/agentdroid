package com.mohabfawzy.agentdroid.home.layout

sealed interface DockCell {
    data class Slot(val position: Int) : DockCell
    data object Orb : DockCell
}

object DockLayout {
    /**
     * The dock from left to right: [dockSize] app slots, with the orb in the middle
     * while AI is on. With AI off the orb's place is a normal slot, numbered
     * [dockSize] (slot 4 of a 4-slot dock), so the other slots keep their positions.
     */
    fun arrange(dockSize: Int, aiEnabled: Boolean): List<DockCell> {
        val middle = (dockSize + 1) / 2
        val slots = (0 until dockSize).map<Int, DockCell> { DockCell.Slot(it) }
        val centre: DockCell = if (aiEnabled) DockCell.Orb else DockCell.Slot(dockSize)
        return slots.take(middle) + centre + slots.drop(middle)
    }
}
