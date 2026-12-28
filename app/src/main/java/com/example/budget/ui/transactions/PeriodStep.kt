package com.example.budget.ui.transactions

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The whole calendar month as a range. */
fun YearMonth.toUtcRange(): UtcDateRange = UtcDateRange(atDay(1), atEndOfMonth())

/** The calendar month this range covers exactly, or null for any other range. */
fun UtcDateRange.wholeMonth(): YearMonth? {
    val month = YearMonth.from(startInclusive)
    return if (startInclusive == month.atDay(1) && endInclusive == month.atEndOfMonth()) month else null
}

/** [steps] ranges away from this one: whole months move month by month, anything else by its own length. */
fun UtcDateRange.shifted(steps: Long): UtcDateRange {
    wholeMonth()?.let { return it.plusMonths(steps).toUtcRange() }
    val days = ChronoUnit.DAYS.between(startInclusive, endInclusive).plus(1).times(steps)
    return UtcDateRange(startInclusive.plusDays(days), endInclusive.plusDays(days))
}

/** Whether one step forward still gives a period that has begun by [today]. */
fun UtcDateRange.canStepForward(today: LocalDate): Boolean = shifted(1).startInclusive <= today

object PeriodLabels {
    private val locale = Locale("ru", "RU")
    private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM uuuu", locale)
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("d MMMM", locale)
    private val monthNameFormatter = DateTimeFormatter.ofPattern("LLLL", locale)

    /** "4 декабря 2026", "Ноябрь 2026", "1 — 30 ноября 2026" or "24 ноября — 1 декабря 2026". */
    fun range(range: UtcDateRange): String {
        val start = range.startInclusive
        val end = range.endInclusive
        range.wholeMonth()?.let { return month(it) }
        return when {
            start == end -> start.format(dayFormatter)
            YearMonth.from(start) == YearMonth.from(end) -> "${start.dayOfMonth} — ${end.format(dayFormatter)}"
            start.year == end.year -> "${start.format(dayMonthFormatter)} — ${end.format(dayFormatter)}"
            else -> "${start.format(dayFormatter)} — ${end.format(dayFormatter)}"
        }
    }

    /** "Ноябрь 2026", for headings. */
    fun month(month: YearMonth): String = "${monthName(month)} ${month.year}"

    /** "Ноябрь", when the year is clear from the context. */
    fun monthName(month: YearMonth): String =
        month.format(monthNameFormatter).replaceFirstChar { it.titlecase(locale) }

    /** "ноябрь 2026", inside a sentence. */
    fun monthInSentence(month: YearMonth): String =
        monthName(month).let { it.replaceFirstChar { ch -> ch.lowercase(locale) } } + " ${month.year}"
}
