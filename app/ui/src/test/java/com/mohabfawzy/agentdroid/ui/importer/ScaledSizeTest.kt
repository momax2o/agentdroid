package com.mohabfawzy.agentdroid.ui.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class ScaledSizeTest {
    @Test
    fun aSmallImageIsNeverEnlarged() {
        assertEquals(800 to 600, scaledSize(800, 600, 1568))
    }

    @Test
    fun aTallScreenshotIsShrunkByItsLongerSideKeepingTheShape() {
        assertEquals(784 to 1568, scaledSize(1080, 2160, 1568))
    }

    @Test
    fun theShorterSideNeverReachesZero() {
        assertEquals(1 to 1568, scaledSize(1, 100000, 1568))
    }
}
