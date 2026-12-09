package com.mohabfawzy.agentdroid.ui.ai.actions

import com.mohabfawzy.agentdroid.ai.model.AppMatch
import org.junit.Assert.assertEquals
import org.junit.Test

class AppMatchingTest {
    private val apps = listOf(
        "Maps" to "com.maps", "Maps Go" to "com.mapsgo", "Chrome" to "com.chrome",
        "Photos" to "com.photos", "Google Photos" to "com.gphotos", "Camera" to "com.camera",
    )

    @Test
    fun exactLabelWins() = assertEquals(AppMatch.One("Maps", "com.maps"), pickApp(apps, " maps "))

    @Test
    fun singlePrefixMatches() = assertEquals(AppMatch.One("Chrome", "com.chrome"), pickApp(apps, "chro"))

    @Test
    fun singleContainsMatches() = assertEquals(AppMatch.One("Camera", "com.camera"), pickApp(apps, "amer"))

    @Test
    fun severalContainsIsSeveral() =
        assertEquals(AppMatch.Several(listOf("Photos", "Google Photos")), pickApp(apps, "ho"))

    @Test
    fun severalPrefixIsSeveral() =
        assertEquals(AppMatch.Several(listOf("Maps", "Maps Go")), pickApp(apps, "map"))

    @Test
    fun noneWhenNothingMatches() = assertEquals(AppMatch.None, pickApp(apps, "zzz"))
}
