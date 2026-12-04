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
private const val MIN_LIST_ITEMS = 5

/**
 * Opens the app list by tapping the search bar, which opens the search sheet with all apps. This does
 * not depend on the swipe-up gesture setting (default on a fresh install is the widgets page).
 *
 * Fails loudly unless the sheet is really open: the search field must be focused (it is on screen but
 * unfocused on the home screen), and a scrollable list with at least [MIN_LIST_ITEMS] children must show.
 *
 * Plan 3 replaces this home screen, so these selectors will be redone then.
 */
internal fun MacrobenchmarkScope.openDrawer() {
    findSearchField().click()
    check(device.wait(Until.hasObject(By.pkg(packageName).clazz(SEARCH_FIELD_CLASS).focused(true)), 3_000)) {
        "Search sheet did not open: the search field in $packageName never got focus after the tap"
    }
    check(device.wait(Until.hasObject(By.pkg(packageName).scrollable(true)), 3_000)) {
        "Search sheet did not show a scrollable app list in $packageName"
    }
    val list = checkNotNull(device.findObject(By.pkg(packageName).scrollable(true))) {
        "App list vanished in $packageName"
    }
    check(list.childCount >= MIN_LIST_ITEMS) {
        "App list has only ${list.childCount} items (expected at least $MIN_LIST_ITEMS)"
    }
    device.waitForIdle()
}

/** Flings the list upward. Starts above the keyboard, which the focused search field opens. */
internal fun MacrobenchmarkScope.flingList() {
    val w = device.displayWidth
    val h = device.displayHeight
    device.swipe(w / 2, (h * 0.5f).toInt(), w / 2, (h * 0.15f).toInt(), 8)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.findSearchField() =
    checkNotNull(device.findObject(By.pkg(packageName).clazz(SEARCH_FIELD_CLASS))) {
        "Search field not found in $packageName"
    }
