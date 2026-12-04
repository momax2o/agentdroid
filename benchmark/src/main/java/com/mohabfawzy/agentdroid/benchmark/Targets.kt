package com.mohabfawzy.agentdroid.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

internal const val LAUNCHER_ACTIVITY = "de.mm20.launcher2.ui.launcher.LauncherActivity"
internal const val UPSTREAM_PACKAGE = "de.mm20.launcher2.release"
internal const val SETTINGS_PACKAGE = "com.android.settings"

/** Used only if the `targetAppId` instrumentation argument is missing; matches `benchmark/build.gradle.kts`. */
private const val DEFAULT_TARGET_APP_ID = "com.mohabfawzy.agentdroid.benchmark"

/** Package under test, passed by `testInstrumentationRunnerArguments["targetAppId"]` in the module build file. */
internal val targetPackage: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId") ?: DEFAULT_TARGET_APP_ID

/** Starts the launcher activity directly (no Home role needed) and waits for the first frame. */
internal fun MacrobenchmarkScope.startLauncher(pkg: String = packageName) {
    startActivityAndWait { intent ->
        intent.setClassName(pkg, LAUNCHER_ACTIVITY)
    }
}

private const val SEARCH_FIELD_CLASS = "android.widget.EditText"

/**
 * Swipes up from near the bottom edge to open the drawer / search sheet, and fails loudly if the
 * search field (shown by the open sheet) does not appear, instead of measuring an idle screen.
 */
internal fun MacrobenchmarkScope.openDrawer() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.85f).toInt(), w / 2, (h * 0.25f).toInt(), 25)
    check(device.wait(Until.hasObject(By.pkg(packageName).clazz(SEARCH_FIELD_CLASS)), 3_000)) {
        "Drawer did not open: no search field found in $packageName after the swipe-up"
    }
}

internal fun MacrobenchmarkScope.flingList() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.8f).toInt(), w / 2, (h * 0.2f).toInt(), 12)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.findSearchField() =
    checkNotNull(device.findObject(By.pkg(packageName).clazz(SEARCH_FIELD_CLASS))) {
        "Search field not found in $packageName"
    }
