package com.example.budget.ui.transactions

import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.stats.TypeSums
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One card of the list, together with the day heading it may open. */
data class TransactionListItem(
    val transaction: TransactionDayRow,
    /** "28 октября" when the card opens a day; null when it continues a day or the list is not grouped. */
    val dayHeading: String?,
    val dayExpense: Double,
    val dayIncome: Double,
    /** Whether the card shows the full date: only in lists that are not grouped by days. */
    val fullDate: Boolean
)

private val locale = Locale("ru", "RU")
private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM", locale)
private val dayWithYearFormatter = DateTimeFormatter.ofPattern("d MMMM uuuu", locale)

/**
 * Cards for a list in display order, each day opened by a heading with that day's totals.
 * The year is left out of a heading unless the day is from another year than [referenceYear].
 */
fun groupTransactionsByDay(
    rows: List<TransactionDayRow>,
    zone: ZoneId,
    referenceYear: Int
): List<TransactionListItem> {
    val daySums = HashMap<LocalDate, TypeSums>()
    for (row in rows) {
        val day = dayOf(row, zone)
        daySums[day] = (daySums[day] ?: TypeSums.ZERO) + row
    }
    val opened = HashSet<LocalDate>()
    return rows.map { row ->
        val day = dayOf(row, zone)
        val opensDay = opened.add(day)
        TransactionListItem(
            transaction = row,
            dayHeading = if (opensDay) {
                day.format(if (day.year == referenceYear) dayFormatter else dayWithYearFormatter)
            } else {
                null
            },
            dayExpense = if (opensDay) daySums.getValue(day).expense else 0.0,
            dayIncome = if (opensDay) daySums.getValue(day).income else 0.0,
            fullDate = false
        )
    }
}

/** Cards without day headings: each shows its full date instead. */
fun plainTransactions(rows: List<TransactionDayRow>): List<TransactionListItem> =
    rows.map { TransactionListItem(it, dayHeading = null, dayExpense = 0.0, dayIncome = 0.0, fullDate = true) }

private fun dayOf(row: TransactionDayRow, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(row.createdAt).atZone(zone).toLocalDate()
