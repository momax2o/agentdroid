package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSeedTest {
    private val size = GridSize()
    private fun ids(): () -> String {
        var n = 0
        return { "id${n++}" }
    }

    private fun key(i: Int) = "app://k$i:k$i.Main"
    private fun gridKeys(l: HomeLayout) = l.grid.map { (it.item as HomeItem.App).key }

    @Test
    fun dockAppsNotRepeatedOnGrid() {
        val plan = HomeSeed.plan(
            dockKeys = listOf(key(0), key(1), key(2), key(3)),
            gridCandidates = (0 until 8).map { key(it) },
            todayStackIds = emptyList(),
            size = size,
            newId = ids(),
        )
        assertEquals((0 until 4).map { DockEntry(it, HomeItem.App(key(it))) }, plan.dock)
        assertEquals((4 until 8).map { key(it) }, gridKeys(plan))
    }

    @Test
    fun gridCappedAt24() {
        val plan = HomeSeed.plan(emptyList(), (0 until 40).map { key(it) }, emptyList(), size, ids())
        assertEquals(24, plan.grid.size)
        assertEquals((0 until 24).map { key(it) }, gridKeys(plan))
        // Row-major on page 0, every cell distinct.
        assertTrue(plan.grid.all { it.page == 0 })
        assertEquals((0 until 24).map { it % 4 to it / 4 }, plan.grid.map { it.x to it.y })
        assertEquals(24, plan.grid.map { it.id }.toSet().size)
    }

    @Test
    fun duplicatesDropped() {
        val plan = HomeSeed.plan(
            dockKeys = listOf(key(0)),
            gridCandidates = listOf(key(1), key(2), key(1), key(0), key(2), key(3)),
            todayStackIds = emptyList(),
            size = size,
            newId = ids(),
        )
        assertEquals(listOf(key(1), key(2), key(3)), gridKeys(plan))
    }

    @Test
    fun todayIsCopiedAndSeededIsTrue() {
        val plan = HomeSeed.plan(emptyList(), emptyList(), listOf("a", "b"), size, ids())
        assertEquals(listOf("a", "b"), plan.today)
        assertTrue(plan.seeded)
        assertTrue(plan.grid.isEmpty())
    }
}
