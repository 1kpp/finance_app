package com.example.budget

import com.example.budget.data.FinanceRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinanceRepositoryParseAmountTest {

    @Test
    fun parseAmount_acceptsCommaAndSpaces() {
        assertEquals(5000.5, FinanceRepository.parseAmount("5 000,5")!!, 0.0001)
    }

    @Test
    fun parseAmount_acceptsPastedFromBankNotification() {
        // Non-breaking and narrow spaces plus the currency sign, as banks paste them.
        assertEquals(1234.56, FinanceRepository.parseAmount("1\u00A0234,56\u00A0₽")!!, 0.0001)
        assertEquals(1234.56, FinanceRepository.parseAmount("1\u202F234,56 ₽")!!, 0.0001)
        assertEquals(1234.56, FinanceRepository.parseAmount("₽1 234,56")!!, 0.0001)
        assertEquals(1234.56, FinanceRepository.parseAmount("1234,56 руб.")!!, 0.0001)
    }

    @Test
    fun parseAmount_choosesDecimalByLastSeparator() {
        // Russian thousands with dot grouping and comma decimals
        assertEquals(1234.56, FinanceRepository.parseAmount("1.234,56")!!, 0.0001)
        // English style: comma grouping, dot decimals
        assertEquals(1234.56, FinanceRepository.parseAmount("1,234.56")!!, 0.0001)
        // A single dot with three decimals after it is also read as decimal
        assertEquals(1234.56, FinanceRepository.parseAmount("1234.56")!!, 0.0001)
    }

    @Test
    fun parseAmount_rejectsNonPositive() {
        assertNull(FinanceRepository.parseAmount("0"))
        assertNull(FinanceRepository.parseAmount("-10"))
        assertNull(FinanceRepository.parseAmount("₽"))
    }

    @Test
    fun parseAmount_rejectsGarbage() {
        assertNull(FinanceRepository.parseAmount("abc"))
        assertNull(FinanceRepository.parseAmount(""))
    }
}
