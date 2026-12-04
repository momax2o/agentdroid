package com.mohabfawzy.agentdroid.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        includeInStartupProfile = false,
    ) {
        // Cold start.
        pressHome()
        startLauncher()
        device.waitForIdle()

        // Flip through Home's pages, so the pager and its pages are in the profile.
        repeat(4) { i -> flingPage(towardsEnd = i % 2 == 0) }

        // Open the app drawer (fails if it did not open) and scroll.
        openDrawer()
        flingList()
        flingList()

        // Focus the drawer's search field and type "a", then close.
        val search = findSearchField()
        search.click()
        search.text = "a"
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }
}
