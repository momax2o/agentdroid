package com.mohabfawzy.agentdroid.ui.ai.actions

import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactNumber
import com.mohabfawzy.agentdroid.ai.model.waDigitsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactMatchingTest {
    private fun row(id: Long, name: String, number: String, superPrimary: Boolean = false) =
        PhoneRow(id, name, number, superPrimary)

    @Test
    fun pickContactPrefersExactName() {
        val rows = listOf(row(1, "Sara Ahmed", "+201001234567"), row(2, "Sara", "+201111111111"))
        val match = pickContact(rows, "Sara") as ContactMatch.One
        assertEquals("Sara", match.displayName)
    }

    @Test
    fun matchingIgnoresCaseAndSpaces() {
        val match = pickContact(listOf(row(1, "Sara", "+201001234567")), "  sARA ")
        assertEquals("Sara", (match as ContactMatch.One).displayName)
    }

    @Test
    fun severalPrefixMatches() {
        val rows = listOf(
            row(1, "Sara Ahmed", "+201"), row(2, "Sara Kamal", "+202"),
            row(3, "Sarah Ali", "+203"), row(4, "Sarab Z", "+204"), row(5, "Mona Sara", "+205"),
        )
        val match = pickContact(rows, "Sara") as ContactMatch.Several
        assertEquals(listOf("Sara Ahmed", "Sara Kamal", "Sarah Ali"), match.names)
    }

    @Test
    fun containsMatchesWhenNothingStartsWith() {
        val match = pickContact(listOf(row(1, "Mona Sara", "+205")), "Sara")
        assertEquals("Mona Sara", (match as ContactMatch.One).displayName)
    }

    @Test
    fun oneCarriesEveryNumberWithSuperPrimaryFlag() {
        val rows = listOf(
            row(1, "Sara", "+20 100 123 4567"),
            row(1, "Sara", "+201001234567", superPrimary = true),
            row(1, "Sara", "01111111111"),
            row(1, "Sara", "+44 (0)20 7946 0018"),
        )
        val match = pickContact(rows, "Sara") as ContactMatch.One
        assertEquals(
            listOf(
                ContactNumber("+20 100 123 4567", "201001234567", isSuperPrimary = true),
                ContactNumber("01111111111", null),
                ContactNumber("+44 (0)20 7946 0018", "442079460018"),
            ),
            match.numbers,
        )
    }

    @Test
    fun noneWhenNothingMatches() {
        assertEquals(ContactMatch.None, pickContact(listOf(row(1, "Sara", "+201")), "Omar"))
        assertEquals(ContactMatch.None, pickContact(emptyList(), "Sara"))
        assertEquals(ContactMatch.None, pickContact(listOf(row(1, "Sara", "+201")), "  "))
    }

    @Test fun waDigitsFromInternationalNumber() = assertEquals("201001234567", waDigitsOf("+20 100 123 4567"))
    @Test fun waDigitsFromDoubleZero() = assertEquals("201001234567", waDigitsOf("0020 100 123 4567"))
    @Test fun waDigitsNullForLocalNumber() = assertNull(waDigitsOf("010 0123 4567"))
    @Test fun waDigitsStripsTrunkZero() = assertEquals("442079460018", waDigitsOf("+44 (0)20 7946 0018"))

    @Test
    fun likeEscapingProtectsWildcards() {
        assertEquals("50\\%\\_a\\\\b", escapeLike("50%_a\\b"))
    }
}
