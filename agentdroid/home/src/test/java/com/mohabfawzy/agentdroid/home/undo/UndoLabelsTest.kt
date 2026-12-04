package com.mohabfawzy.agentdroid.home.undo

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** M9: the Undo bar never reads " removed". */
@RunWith(RobolectricTestRunner::class)
class UndoLabelsTest {
    private val resources get() = RuntimeEnvironment.getApplication().resources

    @Test
    fun aNamedItemIsNamed() {
        assertEquals("Maps removed", resources.undoRemovedLabel("Maps"))
    }

    @Test
    fun aBlankOrMissingNameFallsBackToItem() {
        assertEquals("Item removed", resources.undoRemovedLabel(null))
        assertEquals("Item removed", resources.undoRemovedLabel(""))
        assertEquals("Item removed", resources.undoRemovedLabel("   "))
    }
}
