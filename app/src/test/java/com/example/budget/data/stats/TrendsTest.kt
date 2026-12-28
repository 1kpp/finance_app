package com.example.budget.data.stats

import com.example.budget.data.db.TransactionAmountRow
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class TrendsTest {
    @Test fun savings() {
        assertNull(TypeSums(12.0, 0.0).savingsPercent)
        assertEquals(25.0, TypeSums(75.0, 100.0).savingsPercent!!, 0.001)
        assertEquals(-50.0, TypeSums(150.0, 100.0).savingsPercent!!, 0.001)
    }

    @Test fun leapMonthAndPartialMonth() {
        val zone = ZoneOffset.UTC
        fun row(day: String, type: String = "expense") =
            TransactionAmountRow(LocalDate.parse(day).atStartOfDay(zone).toInstant().toEpochMilli(), type, 5.0)
        val pace = listOf(
            row("2024-02-29"), row("2024-03-01"), row("2024-03-01"),
            row("2024-03-02", "income"), row("2024-03-03")
        ).pace(YearMonth.of(2024, 3), LocalDate.of(2024, 3, 2), zone)
        assertEquals(List(28) { 0.0 } + 5.0, pace.previous)
        assertEquals(listOf(10.0, 10.0), pace.current)
    }
}
