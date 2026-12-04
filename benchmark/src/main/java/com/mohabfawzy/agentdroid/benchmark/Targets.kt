package com.mohabfawzy.agentdroid.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry

internal const val LAUNCHER_ACTIVITY = "de.mm20.launcher2.ui.launcher.LauncherActivity"
internal const val AGENTDROID_BENCHMARK_PACKAGE = "com.mohabfawzy.agentdroid"
internal const val UPSTREAM_PACKAGE = "de.mm20.launcher2.release"

/** Package under test: the Baseline Profile plugin passes `targetAppId`; otherwise the plugin-generated benchmarkRelease build (applicationId without suffix). */
internal val targetPackage: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId")
        ?: AGENTDROID_BENCHMARK_PACKAGE

/** Starts the launcher activity directly (no Home role needed) and waits for the first frame. */
internal fun MacrobenchmarkScope.startLauncher(pkg: String = packageName) {
    startActivityAndWait { intent ->
        intent.setClassName(pkg, LAUNCHER_ACTIVITY)
    }
}

/** Swipes up from the bottom edge to open the app drawer / search sheet. */
internal fun MacrobenchmarkScope.openDrawer() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.95f).toInt(), w / 2, (h * 0.25f).toInt(), 25)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.flingList() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.8f).toInt(), w / 2, (h * 0.2f).toInt(), 12)
    device.waitForIdle()
}
