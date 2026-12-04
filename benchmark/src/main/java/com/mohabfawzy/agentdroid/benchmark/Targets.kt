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

/** The Home chrome's labels (`home_open_drawer` and `home_dock` in `:agentdroid:home`). */
internal const val APPS_AND_SEARCH_DESC = "Apps and search"
internal const val DOCK_DESC = "Dock"

private fun MacrobenchmarkScope.appsAndSearchButton() =
    device.findObject(By.pkg(packageName).desc(APPS_AND_SEARCH_DESC))

/**
 * Opens the app drawer from Home (F11). Home has no search field any more: it opens by swiping up from
 * the dock, or by tapping the "Apps and search" button beside the page dots. The swipe is the real
 * gesture, so it goes first, starting on the dock's leftmost app slot (the orb in the middle is left
 * alone). If the drawer has not taken over after that, the button is tapped. This does not depend on
 * any setting.
 *
 * Fails loudly unless the drawer is really open: Home's "Apps and search" button must be gone (it is
 * on screen on every page that has the dock, and Home's own pages can scroll, so a scrollable list
 * alone proves nothing), and a scrollable list with at least [MIN_LIST_ITEMS] children must show.
 * The search field is not required to be focused: the keyboard opens only if the user asked for it.
 */
internal fun MacrobenchmarkScope.openDrawer() {
    val dock = device.findObject(By.pkg(packageName).desc(DOCK_DESC))
    if (dock != null) {
        val bounds = dock.visibleBounds
        val x = bounds.left + bounds.width() / 8
        device.swipe(x, bounds.centerY(), x, (device.displayHeight * 0.25f).toInt(), 12)
    }
    if (!device.wait(Until.gone(By.pkg(packageName).desc(APPS_AND_SEARCH_DESC)), 3_000)) {
        // The swipe did not take (or there was no dock to start on): tap the button instead.
        val button = checkNotNull(appsAndSearchButton()) {
            "Neither the dock nor the \"$APPS_AND_SEARCH_DESC\" button was found in $packageName: is Home showing?"
        }
        button.click()
        check(device.wait(Until.gone(By.pkg(packageName).desc(APPS_AND_SEARCH_DESC)), 3_000)) {
            "Drawer did not open: Home's \"$APPS_AND_SEARCH_DESC\" button is still on screen in $packageName"
        }
    }
    check(device.wait(Until.hasObject(By.pkg(packageName).scrollable(true)), 3_000)) {
        "Drawer did not show a scrollable app list in $packageName"
    }
    val list = checkNotNull(device.findObject(By.pkg(packageName).scrollable(true))) {
        "App list vanished in $packageName"
    }
    check(list.childCount >= MIN_LIST_ITEMS) {
        "App list has only ${list.childCount} items (expected at least $MIN_LIST_ITEMS)"
    }
    device.waitForIdle()
}

/**
 * Swipes across the middle of Home once, to the next page or back. Flings alternate, starting from the
 * Home page, so a run of them never leaves the pager.
 */
internal fun MacrobenchmarkScope.flingPage(towardsEnd: Boolean) {
    val w = device.displayWidth
    val y = device.displayHeight / 2
    val from = if (towardsEnd) (w * 0.8f).toInt() else (w * 0.2f).toInt()
    val to = if (towardsEnd) (w * 0.2f).toInt() else (w * 0.8f).toInt()
    device.swipe(from, y, to, y, 8)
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
