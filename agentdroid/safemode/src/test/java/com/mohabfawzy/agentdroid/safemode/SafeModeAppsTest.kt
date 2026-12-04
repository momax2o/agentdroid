package com.mohabfawzy.agentdroid.safemode

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeModeAppsTest {

    @Test
    fun mergesWorkProfileAndSortsByLabel() {
        val personal = SafeModeSource(
            profileLabel = "Personal",
            apps = listOf(
                SafeModeApp("b", "com.example.b", "Personal"),
                SafeModeApp("A", "com.example.a", "Personal"),
            ),
        )
        val work = SafeModeSource(
            profileLabel = "Work",
            apps = listOf(SafeModeApp("a2", "com.example.a2", "Work")),
        )

        val result = safeModeApps(listOf(personal, work))

        assertEquals(listOf("A", "a2", "b"), result.map { it.label })
        assertEquals(listOf("Personal", "Work", "Personal"), result.map { it.profileLabel })
    }

    @Test
    fun keepsSameAppFromTwoProfiles() {
        val personal = SafeModeSource(
            profileLabel = "Personal",
            apps = listOf(SafeModeApp("Chrome", "com.android.chrome", "Personal")),
        )
        val work = SafeModeSource(
            profileLabel = "Work",
            apps = listOf(SafeModeApp("Chrome", "com.android.chrome", "Work")),
        )

        val result = safeModeApps(listOf(personal, work))

        assertEquals(2, result.size)
        assertEquals(setOf("Personal", "Work"), result.map { it.profileLabel }.toSet())
        assertEquals(listOf("com.android.chrome", "com.android.chrome"), result.map { it.packageName })
    }
}
