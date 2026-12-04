package com.mohabfawzy.agentdroid.ui.home

import com.mohabfawzy.agentdroid.data.DockEntry
import com.mohabfawzy.agentdroid.data.GridEntry
import com.mohabfawzy.agentdroid.data.HomeItem
import com.mohabfawzy.agentdroid.data.HomeLayout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomePruneTest {
    private fun k(name: String) = "app://$name:$name.Main"

    private val layout = HomeLayout(
        dock = listOf(DockEntry(0, HomeItem.App(k("dialer"))), DockEntry(1, HomeItem.App(k("gone")))),
        grid = listOf(
            GridEntry("a", 0, 0, 0, item = HomeItem.App(k("maps"))),
            GridEntry("b", 0, 1, 0, item = HomeItem.App(k("gone2"))),
            GridEntry("w", 0, 2, 0, item = HomeItem.App("app://work.mail:work.mail.Main:10")),
        ),
        seeded = true,
    )

    private class Harness(var layout: HomeLayout) {
        var updates = 0
        val asked = mutableListOf<String>()
        suspend fun update(transform: (HomeLayout) -> HomeLayout) {
            updates++
            layout = transform(layout)
        }
    }

    @Test
    fun prunesTwoSecondsAfterTheLastEmission() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch {
            pruneOnAppChanges(apps, isGone = { h.asked += it; true }, updateLayout = h::update)
        }
        runCurrent()
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals("nothing is written before the debounce is over", 0, h.updates)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, h.updates)
        assertEquals(listOf(k("dialer")), h.layout.dock.map { (it.item as HomeItem.App).key })
        assertEquals(listOf(k("maps")), h.layout.grid.map { (it.item as HomeItem.App).key }.filter { !it.endsWith(":10") })
        job.cancel()
    }

    @Test
    fun aBurstOfEmissionsPrunesOnce() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch { pruneOnAppChanges(apps, isGone = { true }, updateLayout = h::update) }
        runCurrent()
        apps.emit(setOf(k("dialer")))
        advanceTimeBy(1_500)
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(1_500)
        runCurrent()
        assertEquals(0, h.updates)
        advanceTimeBy(500)
        runCurrent()
        assertEquals(1, h.updates)
        job.cancel()
    }

    @Test
    fun anEmptyAppListNeverPrunes() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch { pruneOnAppChanges(apps, isGone = { true }, updateLayout = h::update) }
        runCurrent()
        apps.emit(emptySet())
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(0, h.updates)
        assertEquals(layout, h.layout)
        job.cancel()
    }

    @Test
    fun appsTheListStillHasAreNotAskedAbout() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch {
            pruneOnAppChanges(apps, isGone = { h.asked += it; false }, updateLayout = h::update)
        }
        runCurrent()
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(2_000)
        runCurrent()
        // Only the keys the list lacks are checked against the system (never the work profile's).
        assertEquals(setOf(k("gone"), k("gone2")), h.asked.toSet())
        assertEquals(layout, h.layout)
        job.cancel()
    }

    @Test
    fun anAppTheSystemStillHasIsKept() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        // The list lags behind (an app mid-update): the system still has "gone".
        val job = launch {
            pruneOnAppChanges(apps, isGone = { it == k("gone2") }, updateLayout = h::update)
        }
        runCurrent()
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(h.layout.dock.any { (it.item as HomeItem.App).key == k("gone") })
        assertTrue(h.layout.grid.none { (it.item as HomeItem.App).key == k("gone2") })
        job.cancel()
    }

    @Test
    fun anUnseededLayoutIsLeftAlone() = runTest {
        val h = Harness(layout.copy(seeded = false))
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch { pruneOnAppChanges(apps, isGone = { true }, updateLayout = h::update) }
        runCurrent()
        apps.emit(setOf(k("dialer")))
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(layout.copy(seeded = false), h.layout)
        job.cancel()
    }

    @Test
    fun theSameListTwiceDoesNotPruneTwice() = runTest {
        val h = Harness(layout)
        val apps = MutableSharedFlow<Set<String>>()
        val job = launch { pruneOnAppChanges(apps, isGone = { true }, updateLayout = h::update) }
        runCurrent()
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(2_000)
        runCurrent()
        apps.emit(setOf(k("dialer"), k("maps")))
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, h.updates)
        job.cancel()
    }
}
