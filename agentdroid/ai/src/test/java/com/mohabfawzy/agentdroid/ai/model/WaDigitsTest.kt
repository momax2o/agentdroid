package com.mohabfawzy.agentdroid.ai.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaDigitsTest {
    @Test fun internationalNumber() = assertEquals("201001234567", waDigitsOf("+20 100 123 4567"))
    @Test fun doubleZero() = assertEquals("201001234567", waDigitsOf("0020 100 123 4567"))
    @Test fun localNumberIsNull() = assertNull(waDigitsOf("010 0123 4567"))
    @Test fun trunkZeroIsStripped() = assertEquals("442079460018", waDigitsOf("+44 (0)20 7946 0018"))
    @Test fun punctuationIsFine() = assertEquals("201001234567", waDigitsOf("+20 (100) 123-4567"))
    @Test fun emptyAndJunkAreNull() {
        assertNull(waDigitsOf(""))
        assertNull(waDigitsOf("+"))
        assertNull(waDigitsOf("+20abc"))
        assertNull(waDigitsOf("00"))
    }
}
