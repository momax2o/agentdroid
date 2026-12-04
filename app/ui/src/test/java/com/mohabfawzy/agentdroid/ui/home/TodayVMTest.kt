package com.mohabfawzy.agentdroid.ui.home

import androidx.appcompat.app.AppCompatActivity
import com.mohabfawzy.agentdroid.home.seams.WaitingSnapshot
import com.mohabfawzy.agentdroid.home.today.TimedEvent
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.weather.Forecast
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * F16: the page's idle behaviour, at the level where polling could live. The view model's
 * state is a combine of its sources, so with fakes for every source, and no broadcast,
 * virtual time passing must produce no emission at all.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TodayVMTest {
    private class FakeSources : TodaySources {
        override val aiEnabled = MutableStateFlow(true)
        val nowFlow = MutableStateFlow(LocalTime.of(9, 41))
        override val now: Flow<LocalTime> = nowFlow
        override val is24h: Flow<Boolean> = MutableStateFlow(true)
        override val battery = MutableStateFlow<BatteryInfo?>(null)
        override val events: Flow<List<TimedEvent>> = MutableStateFlow(emptyList())
        override val hasCalendarAccess: Flow<Boolean> = MutableStateFlow(true)
        override val waiting: Flow<WaitingSnapshot> = MutableStateFlow(WaitingSnapshot(emptyList(), null))
        override val weather: Flow<Forecast?> = MutableStateFlow(null)
        override val playing: Flow<Boolean> = MutableStateFlow(false)
        override val todayHasMusicWidget: Flow<Boolean> = MutableStateFlow(false)
        override val favorites: Flow<List<SavableSearchable>> = MutableStateFlow(emptyList())
        override val stackIds: Flow<List<String>> = MutableStateFlow(emptyList())
        var resumes = 0
        var pauses = 0
        var opened = mutableListOf<String?>()
        override fun onResume() { resumes++ }
        override fun onPause() { pauses++ }
        override fun openWaiting(itemId: String?) { opened += itemId }
        override fun requestCalendarAccess(activity: AppCompatActivity) = Unit
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun noEmissionWithoutABroadcastInTwoMinutes() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val sources = FakeSources()
        val vm = TodayVM(sources)
        val seen = mutableListOf<TodayState>()
        val job = launch { vm.state.collect { seen += it } }
        runCurrent()
        assertTrue("the state loaded", seen.last().loaded)
        val settled = seen.size

        advanceTimeBy(120_000)
        runCurrent()
        assertEquals("no emission without a broadcast", settled, seen.size)

        // The same view model does react when a broadcast moves the time.
        sources.nowFlow.value = LocalTime.of(9, 42)
        runCurrent()
        assertEquals(settled + 1, seen.size)
        assertEquals(LocalTime.of(9, 42), seen.last().now)

        advanceTimeBy(120_000)
        runCurrent()
        assertEquals(settled + 1, seen.size)
        job.cancel()
    }

    @Test
    fun theViewModelStartsLoadingAndPassesLifecycleThrough() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val sources = FakeSources()
        val vm = TodayVM(sources)
        assertFalse(vm.state.value.loaded)
        vm.onResume()
        vm.onPause()
        vm.openWaiting(null)
        assertEquals(1, sources.resumes)
        assertEquals(1, sources.pauses)
        assertEquals(listOf<String?>(null), sources.opened)
    }
}
