package com.mohabfawzy.agentdroid.home.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlphabetIndexTest {
    @Test
    fun accentsFold() {
        assertEquals("E", AlphabetIndex.key("Éclair"))
        assertEquals("A", AlphabetIndex.key("àpp"))
        assertEquals("O", AlphabetIndex.key("Öffnen"))
    }

    @Test
    fun digitsGoToHash() {
        assertEquals("#", AlphabetIndex.key("1Password"))
        assertEquals("#", AlphabetIndex.key("2048"))
        assertEquals("#", AlphabetIndex.key("_underscore"))
        assertEquals("#", AlphabetIndex.key(""))
        // A letter is a letter even after leading blanks.
        assertEquals("B", AlphabetIndex.key("  bank"))
    }

    @Test
    fun hashSectionLast() {
        // The input lists the "#" apps first (their code point sorts before letters).
        val labels = listOf("1Password", "2048", "Alarm", "Zoom")
        val sections = AlphabetIndex.build(labels, columns = 4, firstItemIndex = 0)
        assertEquals(listOf("A", "Z", "#"), sections.map { it.letter })
        // The "#" section still points at its own apps, at the front of the input.
        assertEquals(0..1, sections.last().itemRange)
        assertEquals(2..2, sections.first().itemRange)
    }

    @Test
    fun headerIndicesAccountForRows() {
        val labels = listOf("Calc", "Camera", "Chrome", "Clock", "Contacts", "Maps")
        val sections = AlphabetIndex.build(labels, columns = 4, firstItemIndex = 1)
        assertEquals(listOf("C", "M"), sections.map { it.letter })
        // C: header at 1, then two rows (5 apps in 4 columns) at 2 and 3.
        assertEquals(1, sections[0].headerItemIndex)
        assertEquals(0..4, sections[0].itemRange)
        // M: right after those rows.
        assertEquals(4, sections[1].headerItemIndex)
        assertEquals(5..5, sections[1].itemRange)
    }

    @Test
    fun arabicKeepsOwnLetter() {
        assertEquals("و", AlphabetIndex.key("واتساب"))
        assertEquals("ك", AlphabetIndex.key("كاميرا"))
    }

    @Test
    fun otherScriptsKeepTheirOwnLetter() {
        assertEquals("Д", AlphabetIndex.key("дом"))
        assertEquals("あ", AlphabetIndex.key("あぷり"))
    }

    @Test
    fun noAppsNoSections() {
        assertEquals(emptyList<AlphabetSection>(), AlphabetIndex.build(emptyList(), 4, 0))
    }

    @Test
    fun exactRowsDoNotAddAnEmptyRow() {
        val labels = listOf("Aa", "Ab", "Ac", "Ad", "Ba")
        val sections = AlphabetIndex.build(labels, columns = 4, firstItemIndex = 0)
        // A: header 0 + exactly one row (1); B: header 2.
        assertEquals(2, sections[1].headerItemIndex)
    }

    @Test
    fun sortGroupsALetterTogether() {
        val sorted = AlphabetIndex.sortedForSections(listOf("Éclair", "Zoom", "Alarm", "Eggs", "1Pass")) { it }
        assertEquals(listOf("1Pass", "Alarm", "Éclair", "Eggs", "Zoom"), sorted)
        // And the grouped list builds without a repeated letter.
        val sections = AlphabetIndex.build(sorted, 4, 0)
        assertEquals(listOf("A", "E", "Z", "#"), sections.map { it.letter })
    }

    @Test
    fun letterAtFollowsTheFirstVisibleItem() {
        val sections = AlphabetIndex.build(listOf("Calc", "Camera", "Chrome", "Clock", "Contacts", "Maps"), 4, 1)
        assertNull(AlphabetIndex.letterAt(sections, 0)) // the For now block
        assertEquals("C", AlphabetIndex.letterAt(sections, 1))
        assertEquals("C", AlphabetIndex.letterAt(sections, 3)) // a row of C
        assertEquals("M", AlphabetIndex.letterAt(sections, 4))
        assertEquals("M", AlphabetIndex.letterAt(sections, 99))
    }
}
