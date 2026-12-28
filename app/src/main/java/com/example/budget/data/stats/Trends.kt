package com.example.budget.data.stats

import com.example.budget.data.db.TransactionAmountRow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

val TypeSums.savingsPercent: Double?
    get() = if (income > 0) (income - expense) / income * 100 else null

data class SpendingPace(val month: YearMonth, val current: List<Double>, val previous: List<Double>)

fun List<TransactionAmountRow>.pace(month: YearMonth, today: LocalDate, zone: ZoneId): SpendingPace {
    fun cumulative(target: YearMonth): List<Double> {
        val days = when {
            target > YearMonth.from(today) -> 0
            target == YearMonth.from(today) -> today.dayOfMonth
            else -> target.lengthOfMonth()
        }
        val totals = DoubleArray(days)
        for (row in this) {
            if (row.type != TypeSums.TYPE_EXPENSE) continue
            val date = Instant.ofEpochMilli(row.createdAt).atZone(zone).toLocalDate()
            if (YearMonth.from(date) == target && date.dayOfMonth <= days) {
                totals[date.dayOfMonth - 1] += row.amount
            }
        }
        for (i in 1 until days) totals[i] += totals[i - 1]
        return totals.toList()
    }
    return SpendingPace(month, cumulative(month), cumulative(month.minusMonths(1)))
}
