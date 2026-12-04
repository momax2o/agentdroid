package com.mohabfawzy.agentdroid.benchmark

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import android.provider.Settings
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Only meaningful when the app under test holds the Home role: pressing Home must return to it.
 * Run it alone, see the task report.
 */
@RunWith(AndroidJUnit4::class)
class HomePressBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun homeFromSettings() = rule.measureRepeated(
        packageName = targetPackage,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.DEFAULT,
        iterations = 10,
        startupMode = StartupMode.WARM,
        setupBlock = {
            // Open Android Settings so the launcher is in the background.
            val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            InstrumentationRegistry.getInstrumentation().context.startActivity(intent)
            check(device.wait(Until.hasObject(By.pkg(SETTINGS_PACKAGE).depth(0)), 5_000)) {
                "Settings did not come to the foreground"
            }
        },
    ) {
        device.pressHome()
        // Wait for the launcher's root view.
        check(device.wait(Until.hasObject(By.pkg(packageName).depth(0)), 5_000)) {
            "Home press did not reach $packageName: is it set as the Home app?"
        }
        // The new Home (Plan 3) has no search field to look for: its dock is what says Home is showing.
        check(device.wait(Until.hasObject(By.pkg(packageName).desc(DOCK_DESC)), 5_000)) {
            "Home press reached $packageName but Home's dock never showed"
        }
    }
}
