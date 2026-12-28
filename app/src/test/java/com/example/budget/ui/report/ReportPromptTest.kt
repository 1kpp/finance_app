package com.example.budget.ui.report

import com.example.budget.data.stats.MonthSums
import com.example.budget.data.stats.TypeSums
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportPromptTest {

    private fun sums(month: YearMonth, expense: Double, income: Double) =
        MonthSums(month, TypeSums(expense, income))

    @Test
    fun previousMonthWithOperations_isSuggestedOnce() {
        val current = YearMonth.of(2026, 12)
        val previous = current.minusMonths(1)
        val data = listOf(sums(previous, 100.0, 0.0))
        assertEquals(previous, reportPromptMonth(current, data, seenMonth = null))
        // Already handled for this month → not again.
        assertNull(reportPromptMonth(current, data, seenMonth = previous.toString()))
        // Dismissed for some older month → the previous month is offered as usual.
        assertEquals(previous, reportPromptMonth(current, data, seenMonth = "2026-09"))
    }

    @Test
    fun emptyPreviousMonth_isNeverSuggested() {
        val current = YearMonth.of(2026, 12)
        val previous = current.minusMonths(1)
        assertNull(reportPromptMonth(current, emptyList(), seenMonth = null))
        assertNull(reportPromptMonth(current, listOf(sums(previous, 0.0, 0.0)), seenMonth = null))
        // Operations only in older months do not count.
        assertNull(reportPromptMonth(current, listOf(sums(previous.minusMonths(2), 50.0, 0.0)), seenMonth = null))
    }
}
