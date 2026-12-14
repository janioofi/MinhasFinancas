package com.janioofi.minhasfinancas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyInputTest {
    @Test
    fun parsesBrazilianCurrencyWithoutFloatingPointRounding() {
        assertEquals(123456L, amountToCents("R$ 1.234,56"))
        assertEquals(1990L, amountToCents("19,90"))
        assertEquals(100L, amountToCents("1"))
    }

    @Test
    fun rejectsInvalidPrecisionAndOverflow() {
        assertNull(amountToCents("1,234"))
        assertNull(amountToCents("abc"))
        assertNull(amountToCents("92233720368547758,08"))
    }

    @Test
    fun sanitizesMoneyInputToDigitsAndOneDecimalSeparator() {
        assertEquals("12,34", sanitizeMoneyInput("R$ 1a2,3b4"))
        assertEquals("0,5", sanitizeMoneyInput(",5"))
        assertEquals("1,23", sanitizeMoneyInput("1.234"))
    }
}
