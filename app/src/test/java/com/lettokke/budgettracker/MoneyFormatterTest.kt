package com.lettokke.budgettracker

import com.lettokke.budgettracker.domain.logic.MoneyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun formatIndianGrouping() {
        assertEquals("₹0", MoneyFormatter.formatInr(0L))
        assertEquals("₹500", MoneyFormatter.formatInr(50_000L))
        assertEquals("₹1,250", MoneyFormatter.formatInr(125_000L))
        assertEquals("₹1,25,000", MoneyFormatter.formatInr(12_500_000L))
        assertEquals("₹12,34,567.50", MoneyFormatter.formatInr(123_456_750L))
        assertEquals("-₹250.25", MoneyFormatter.formatInr(-25_025L))
    }

    @Test
    fun parseToPaiseExact() {
        assertEquals(25_000L, MoneyFormatter.parseToPaise("250"))
        assertEquals(125_050L, MoneyFormatter.parseToPaise("₹1,250.50"))
        assertEquals(9_950L, MoneyFormatter.parseToPaise("99.5"))
        assertEquals(0L, MoneyFormatter.parseToPaise("0", allowZero = true))
        assertNull(MoneyFormatter.parseToPaise("0", allowZero = false))
        assertNull(MoneyFormatter.parseToPaise("-50"))
        assertNull(MoneyFormatter.parseToPaise("12.345"))
        assertNull(MoneyFormatter.parseToPaise("abc"))
        assertNull(MoneyFormatter.parseToPaise(""))
    }
}
