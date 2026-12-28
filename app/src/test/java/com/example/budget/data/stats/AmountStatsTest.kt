package com.example.budget.data.stats

import com.example.budget.data.db.TransactionAmountRow
import com.example.budget.data.db.TransactionDayRow
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountStatsTest {

    private fun row(month: Int, day: Int, type: String, amount: Double) = TransactionAmountRow(
        createdAt = YearMonth.of(2026, month).atDay(day)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        type = type,
        amount = amount
    )

    @Test
    fun sumByMonth_fillsEmptyMonthsWithZeros() {
        val rows = listOf(
            row(1, 5, "expense", 100.0),
            row(3, 2, "income", 50.0)
        )
        val months = rows.sumByMonth(YearMonth.of(2026, 1), YearMonth.of(2026, 3), ZoneOffset.UTC)
        assertEquals(3, months.size)
        assertEquals(100.0, months[0].sums.expense, 0.0001)
        assertEquals(0.0, months[1].sums.expense, 0.0001)
        assertEquals(50.0, months[2].sums.income, 0.0001)
    }

    @Test
    fun sumByMonth_ignoresRowsOutsideWindow() {
        val rows = listOf(row(1, 1, "expense", 10.0), row(4, 1, "expense", 90.0))
        val months = rows.sumByMonth(YearMonth.of(2026, 2), YearMonth.of(2026, 3), ZoneOffset.UTC)
        assertEquals(0.0, months.sumOf { it.sums.expense }, 0.0001)
    }

    @Test
    fun typeSums_splitsByType() {
        val rows = listOf(
            TransactionDayRow(
                id = 1, userId = 1, tagId = null, amount = 10.0, type = "expense",
                category = null, description = null, createdAt = 0, tagName = null
            ),
            TransactionDayRow(
                id = 2, userId = 1, tagId = null, amount = 30.0, type = "income",
                category = null, description = null, createdAt = 0, tagName = null
            )
        )
        val sums = rows.typeSums()
        assertEquals(10.0, sums.expense, 0.0001)
        assertEquals(30.0, sums.income, 0.0001)
    }
}
