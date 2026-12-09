package com.mohabfawzy.agentdroid.ui.duet

import com.mohabfawzy.agentdroid.home.seams.DuetUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DuetWaitingSourceTest {
    private val fake = FakeDuetSource()
    private val sheet = DuetSheetController()
    private val waiting = DuetWaitingSource(fake, sheet, "Duet", "Claude")

    @Test
    fun openNullShowsList() {
        waiting.open(null)
        assertEquals(DuetSheetRequest.List, sheet.request.value)
    }

    @Test
    fun openItemShowsSession() {
        waiting.open("duet:s1")
        assertEquals(DuetSheetRequest.Session("s1", fromList = false), sheet.request.value)
    }

    @Test
    fun openItemFromAnOpenListRemembersTheList() {
        sheet.showList()
        waiting.open("duet:s1")
        assertEquals(DuetSheetRequest.Session("s1", fromList = true), sheet.request.value)
    }

    @Test
    fun snapshotFollowsSource() = runBlocking {
        fake.flow.value = DuetUiState.Live(listOf(testSession("s1"), testSession("s2", needsYou = false)))
        val snapshot = waiting.snapshot.first()
        assertEquals(listOf("duet:s1"), snapshot.items.map { it.id })
        assertEquals("Duet", snapshot.items.single().sourceLabel)
    }

    @Test
    fun accessOffIsEmpty() = runBlocking {
        fake.flow.value = DuetUiState.AccessOff
        assertEquals(emptyList<Any>(), waiting.snapshot.first().items)
    }
}
