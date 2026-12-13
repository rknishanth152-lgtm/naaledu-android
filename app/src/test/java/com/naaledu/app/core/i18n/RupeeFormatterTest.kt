package com.naaledu.app.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RupeeFormatterTest {

    // ---------------------------------------------------------------- TC-14
    @Test
    fun `TC-14 Indian rupee grouping from paise`() {
        assertEquals("₹0", RupeeFormatter.format(0))
        assertEquals("₹1", RupeeFormatter.format(100))
        assertEquals("₹600", RupeeFormatter.format(60_000))
        assertEquals("₹2,450", RupeeFormatter.format(245_000))
        assertEquals("₹99,999", RupeeFormatter.format(9_999_900))
        assertEquals("₹1,20,000", RupeeFormatter.format(12_000_000))
        assertEquals("₹12,34,567", RupeeFormatter.format(123_456_700))
        assertEquals("₹1,23,45,678", RupeeFormatter.format(1_234_567_800))
    }

    @Test
    fun `TC-14 paise and negatives`() {
        assertEquals("₹225.50", RupeeFormatter.format(22_550))
        assertEquals("₹0.05", RupeeFormatter.format(5))
        assertEquals("₹1,000.01", RupeeFormatter.format(100_001))
        assertEquals("-₹350", RupeeFormatter.format(-35_000))
        assertEquals("+ ₹250", RupeeFormatter.formatSigned(25_000, isCredit = true))
        assertEquals("− ₹1,000", RupeeFormatter.formatSigned(100_000, isCredit = false))
    }

    @Test
    fun `TC-14 Indian grouping of plain numbers`() {
        assertEquals("999", RupeeFormatter.groupIndian(999))
        assertEquals("1,000", RupeeFormatter.groupIndian(1_000))
        assertEquals("10,000", RupeeFormatter.groupIndian(10_000))
        assertEquals("1,00,000", RupeeFormatter.groupIndian(100_000))
        assertEquals("10,00,00,000", RupeeFormatter.groupIndian(100_000_000))
    }

    @Test
    fun `TC-14 keypad digits to paise`() {
        assertEquals(20_000L, RupeeFormatter.rupeesDigitsToPaise("200"))
        assertNull(RupeeFormatter.rupeesDigitsToPaise(""))
        assertNull(RupeeFormatter.rupeesDigitsToPaise("2a"))
    }

    @Test
    fun `TC-14 half-day formatters for cards and the register`() {
        assertEquals("5½", DayCountFormatter.fraction(11))
        assertEquals("5", DayCountFormatter.fraction(10))
        assertEquals("½", DayCountFormatter.fraction(1))
        assertEquals("0", DayCountFormatter.fraction(0))
        assertEquals("5 1/2", DayCountFormatter.register(11))
        assertEquals("1/2", DayCountFormatter.register(1))
        assertEquals("7", DayCountFormatter.register(14))
    }

    @Test
    fun `DayCountFormatter pluralQuantity selects singular for half and 1 day and plural otherwise`() {
        assertEquals(2, DayCountFormatter.pluralQuantity(0))  // 0 days
        assertEquals(1, DayCountFormatter.pluralQuantity(1))  // ½ day
        assertEquals(1, DayCountFormatter.pluralQuantity(2))  // 1 day
        assertEquals(2, DayCountFormatter.pluralQuantity(3))  // 1½ days
        assertEquals(2, DayCountFormatter.pluralQuantity(4))  // 2 days
        assertEquals(2, DayCountFormatter.pluralQuantity(11)) // 5½ days
    }
}
