package com.example.mobile.util

import com.example.mobile.model.StatementEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {
    @Test fun parseAmount_acceptsCommaAndDot() {
        assertEquals("10.50", parseAmountInput("10,5"))
        assertEquals("10.50", parseAmountInput("10.50"))
        assertEquals("7.00", parseAmountInput(" 7 "))
    }

    @Test fun parseAmount_rejectsInvalidValues() {
        assertNull(parseAmountInput(""))
        assertNull(parseAmountInput("0"))
        assertNull(parseAmountInput("0,00"))
        assertNull(parseAmountInput("-5"))
        assertNull(parseAmountInput("1,234"))
        assertNull(parseAmountInput("abc"))
    }

    @Test fun normalizePhone_addsBrazilCountryCode() {
        assertEquals("+5511999999999", normalizePhone("(11) 99999-9999"))
        assertEquals("+5511999999999", normalizePhone("+55 11 99999-9999"))
        assertEquals("", normalizePhone(""))
    }

    @Test fun displayDate_formatsIsoTimestamp() {
        val entry = StatementEntry(
            id = 1,
            amount = "150.00",
            operationType = "debit",
            status = "completed",
            createdAt = "2026-11-30T14:15:00Z"
        )
        assertTrue(entry.displayDate.contains("30/11/2026"))
    }

    @Test fun displayDate_handlesNullOrInvalidDate() {
        val entryNull = StatementEntry(
            id = 1,
            amount = "150.00",
            operationType = "debit",
            status = "completed",
            createdAt = null
        )
        assertEquals("Data não informada", entryNull.displayDate)

        val entryInvalid = StatementEntry(
            id = 1,
            amount = "150.00",
            operationType = "debit",
            status = "completed",
            createdAt = "invalid-date"
        )
        assertEquals("invalid-da", entryInvalid.displayDate)
    }
}
