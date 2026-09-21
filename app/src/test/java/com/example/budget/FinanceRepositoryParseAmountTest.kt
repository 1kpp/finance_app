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
    fun parseAmount_rejectsNonPositive() {
        assertNull(FinanceRepository.parseAmount("0"))
        assertNull(FinanceRepository.parseAmount("-10"))
    }

    @Test
    fun parseAmount_rejectsGarbage() {
        assertNull(FinanceRepository.parseAmount("abc"))
    }
}
