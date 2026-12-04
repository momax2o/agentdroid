package com.mohabfawzy.agentdroid.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = targetPackage,
        includeInStartupProfile = true,
    ) {
        // Cold start.
        pressHome()
        startLauncher()
        device.waitForIdle()

        // Open the drawer and scroll.
        openDrawer()
        flingList()
        flingList()

        // Type "a" into search, then close.
        val search = device.findObject(By.clazz("android.widget.EditText"))
        if (search != null) {
            search.click()
            search.text = "a"
            device.waitForIdle()
        }
        device.pressBack()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }
}
