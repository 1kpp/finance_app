package com.example.budget.ui.transactions

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodStepTest {

    private fun range(y1: Int, m1: Int, d1: Int, y2: Int = y1, m2: Int = m1, d2: Int = d1) =
        UtcDateRange(LocalDate.of(y1, m1, d1), LocalDate.of(y2, m2, d2))

    @Test
    fun wholeMonth_recognizesMonthBoundsOnly() {
        assertEquals(YearMonth.of(2026, 11), range(2026, 11, 1, 2026, 11, 30).wholeMonth())
        assertNull(range(2026, 11, 3, 2026, 11, 30).wholeMonth())
        assertNull(range(2026, 11, 1, 2026, 12, 1).wholeMonth())
        assertNull(range(2026, 5, 10, 2026, 5, 10).wholeMonth())
    }

    @Test
    fun shifted_monthRangeStepsByMonth_evenAcrossFebruary() {
        assertEquals(range(2026, 2, 1, 2026, 2, 28), range(2026, 1, 1, 2026, 1, 31).shifted(1))
        assertEquals(range(2026, 3, 1, 2026, 3, 31), range(2026, 2, 1, 2026, 2, 28).shifted(1))
        assertEquals(range(2025, 12, 1, 2025, 12, 31), range(2026, 1, 1, 2026, 1, 31).shifted(-1))
    }

    @Test
    fun shifted_otherRangeStepsByItsOwnLength() {
        // The next window starts the day after the previous one ends.
        assertEquals(
            range(2026, 11, 26, 2026, 12, 3),
            range(2026, 11, 18, 2026, 11, 25).shifted(1)
        )
        assertEquals(range(2026, 5, 9, 2026, 5, 9), range(2026, 5, 10, 2026, 5, 10).shifted(-1))
    }

    @Test
    fun canStepForward_blocksOnlyUnstartedPeriods() {
        val today = LocalDate.of(2026, 12, 4)
        // The next month has not begun yet.
        assertFalse(range(2026, 12, 1, 2026, 12, 31).canStepForward(today))
        assertFalse(range(2026, 12, 7, 2026, 12, 14).canStepForward(today)) // future week
        assertTrue(range(2026, 11, 7, 2026, 11, 14).canStepForward(today))
    }

    @Test
    fun labels_monthAndRange() {
        assertEquals("Ноябрь 2026", PeriodLabels.month(YearMonth.of(2026, 11)))
        assertEquals("ноябрь 2026", PeriodLabels.monthInSentence(YearMonth.of(2026, 11)))
        assertEquals("Ноябрь 2026", PeriodLabels.range(range(2026, 11, 1, 2026, 11, 30)))
        assertEquals("4 декабря 2026", PeriodLabels.range(range(2026, 12, 4)))
        assertEquals("5 — 30 ноября 2026", PeriodLabels.range(range(2026, 11, 5, 2026, 11, 30)))
        assertEquals("24 ноября — 1 декабря 2026", PeriodLabels.range(range(2026, 11, 24, 2026, 12, 1)))
        assertEquals("29 декабря 2026 — 2 января 2027", PeriodLabels.range(range(2026, 12, 29, 2027, 1, 2)))
    }
}
