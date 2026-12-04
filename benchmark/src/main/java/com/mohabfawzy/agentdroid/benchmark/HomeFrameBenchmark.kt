package com.mohabfawzy.agentdroid.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing of the new Home: page flings, then the drawer. Each iteration starts the launcher,
 * flings across the middle of Home 20 times (alternating, so the pager is never pushed past an end),
 * opens the drawer, scrolls its list and goes back.
 *
 * Partial compilation uses the baseline profile when the APK has one and runs without it otherwise
 * (a bare `Partial()` would throw). Task 11 takes the numbers.
 */
@RunWith(AndroidJUnit4::class)
class HomeFrameBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun swipePagesAndOpenDrawer() = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.UseIfAvailable),
        iterations = 5,
        startupMode = null,
        setupBlock = { pressHome() },
    ) {
        startLauncher()
        repeat(PAGE_FLINGS) { i -> flingPage(towardsEnd = i % 2 == 0) }
        openDrawer()
        flingList()
        device.pressBack()
        device.waitForIdle()
    }

    private companion object {
        const val PAGE_FLINGS = 20
    }
}
