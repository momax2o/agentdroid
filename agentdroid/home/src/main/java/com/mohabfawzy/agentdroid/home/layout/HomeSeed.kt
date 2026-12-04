package com.mohabfawzy.agentdroid.home.layout

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout

object HomeSeed {
    /**
     * The first layout. [dockKeys] fill dock positions 0..n-1. [gridCandidates], in
     * order and without the dock's apps or repeats, fill page 0 row by row, at most
     * a full page. [todayStackIds] become the Today column.
     */
    fun plan(
        dockKeys: List<String>,
        gridCandidates: List<String>,
        todayStackIds: List<String>,
        size: GridSize,
        newId: () -> String,
    ): HomeLayout {
        val dockSet = dockKeys.toSet()
        val gridKeys = gridCandidates.filterNot { it in dockSet }.distinct().take(size.columns * size.rows)
        return HomeLayout(
            dock = dockKeys.mapIndexed { position, key -> DockEntry(position, HomeItem.App(key)) },
            grid = gridKeys.mapIndexed { i, key ->
                GridEntry(newId(), page = 0, x = i % size.columns, y = i / size.columns, item = HomeItem.App(key))
            },
            today = todayStackIds,
            seeded = true,
        )
    }
}
