package com.example.budget.ui.transactions

import com.example.budget.data.db.TransactionDayRow
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionListItemTest {

    private fun row(id: Long, day: Int, hour: Int, type: String = "expense", amount: Double = 10.0) =
        TransactionDayRow(
            id = id,
            userId = 1,
            tagId = null,
            amount = amount,
            type = type,
            category = null,
            description = null,
            createdAt = LocalDate.of(2026, 10, day).atTime(hour, 0).atZone(ZoneOffset.UTC)
                .toInstant().toEpochMilli(),
            tagName = null
        )

    @Test
    fun grouping_opensEachDayOnce_inDisplayOrder() {
        val items = groupTransactionsByDay(
            listOf(row(1, 28, 11), row(2, 28, 8), row(3, 27, 19)),
            ZoneOffset.UTC,
            referenceYear = 2026
        )

        assertEquals(listOf(1L, 2L, 3L), items.map { it.transaction.id })
        assertEquals("28 октября", items[0].dayHeading)
        assertNull(items[1].dayHeading)
        assertEquals("27 октября", items[2].dayHeading)
        assertFalse(items.any { it.fullDate })
    }

    @Test
    fun grouping_carriesTheDayTotals_onTheOpeningCardOnly() {
        val items = groupTransactionsByDay(
            listOf(row(1, 28, 11, amount = 20.0), row(2, 28, 8, amount = 10.0), row(3, 28, 7, type = "income", amount = 5.0)),
            ZoneOffset.UTC,
            referenceYear = 2026
        )

        assertEquals(30.0, items[0].dayExpense, 0.0001)
        assertEquals(5.0, items[0].dayIncome, 0.0001)
        assertEquals(0.0, items[1].dayExpense, 0.0001)
        assertEquals(0.0, items[2].dayIncome, 0.0001)
    }

    @Test
    fun grouping_namesTheYearWhenItDiffersFromTheReferenceYear() {
        val items = groupTransactionsByDay(
            listOf(row(1, 28, 11), row(2, 2, 9)),
            ZoneOffset.UTC,
            referenceYear = 2027
        )

        assertEquals("28 октября 2026", items[0].dayHeading)
        assertEquals("2 октября 2026", items[1].dayHeading)
    }

    @Test
    fun grouping_countsDaysInTheZoneOfTheDisplayedTime() {
        // 22:30 UTC on Oct 28 is already 01:30 on Oct 29 in Moscow, where the time is shown as 01:30.
        val lateEvening = LocalDate.of(2026, 10, 28).atTime(22, 30).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
        val row = row(1, 28, 11).copy(createdAt = lateEvening)

        val inMoscow = groupTransactionsByDay(listOf(row), ZoneId.of("Europe/Moscow"), 2026)
        val inUtc = groupTransactionsByDay(listOf(row), ZoneOffset.UTC, 2026)

        assertEquals("29 октября", inMoscow.single().dayHeading)
        assertEquals("28 октября", inUtc.single().dayHeading)
    }

    @Test
    fun plainList_showsFullDatesAndNoHeadings() {
        val items = plainTransactions(listOf(row(1, 28, 11), row(2, 27, 8)))

        assertTrue(items.all { it.fullDate && it.dayHeading == null })
        assertEquals(listOf(1L, 2L), items.map { it.transaction.id })
    }
}
