package com.mohabfawzy.agentdroid.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gate M5: a stack's VM lives as long as the stack, not as long as the activity. */
class WidgetStackStoresTest {
    private class Probe : ViewModel() {
        var cleared = false

        init {
            addCloseable { cleared = true }
        }
    }

    private val factory = viewModelFactory { initializer { Probe() } }

    private fun WidgetStackStores.vmFor(stackId: String): Probe =
        ViewModelProvider(ownerFor(stackId).viewModelStore, factory)["widget-stack-$stackId", Probe::class.java]

    @Test
    fun aStackKeepsItsVmWhileItIsInTheLayout() {
        val stores = WidgetStackStores()
        val first = stores.vmFor("a")
        stores.retainOnly(setOf("a", "b"))
        assertSame("same VM, e.g. after Undo", first, stores.vmFor("a"))
        assertFalse(first.cleared)
    }

    @Test
    fun aStackGoneFromTheLayoutHasItsVmCleared() {
        val stores = WidgetStackStores()
        val a = stores.vmFor("a")
        val b = stores.vmFor("b")
        stores.retainOnly(setOf("b"))
        assertTrue("the removed stack's VM is cleared", a.cleared)
        assertFalse("the other stack's is not", b.cleared)
        assertEquals(1, stores.size)
        // Should the ID ever come back, it gets a fresh VM.
        assertNotSame(a, stores.vmFor("a"))
    }
}
