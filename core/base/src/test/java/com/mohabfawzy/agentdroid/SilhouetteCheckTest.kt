package com.mohabfawzy.agentdroid

import de.mm20.launcher2.icons.SilhouetteCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilhouetteCheckTest {
    private fun alphas(opaque: Int, total: Int = 100) =
        IntArray(total) { if (it < opaque) 255 else 0 }

    @Test
    fun aGlyphIsASilhouette() = assertTrue(SilhouetteCheck.isSilhouette(alphas(35)))

    @Test
    fun aFullBleedSquareIsNot() = assertFalse(SilhouetteCheck.isSilhouette(alphas(100)))

    @Test
    fun aNearlySolidDiscIsNot() = assertFalse(SilhouetteCheck.isSilhouette(alphas(85)))

    @Test
    fun anEmptyLayerIsNot() = assertFalse(SilhouetteCheck.isSilhouette(alphas(0)))

    @Test
    fun faintPixelsDoNotCount() {
        assertEquals(0f, SilhouetteCheck.coverage(IntArray(50) { 60 }), 0f)
    }
}
