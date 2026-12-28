package com.example.budget.data.stats

import com.example.budget.data.db.TransactionAmountRow
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Anything that only matters for sums: a transaction type and an amount. */
interface TypedAmount {
    val type: String
    val amount: Double
}

data class TypeSums(val expense: Double, val income: Double) {
    operator fun plus(row: TypedAmount): TypeSums = when (row.type) {
        TYPE_EXPENSE -> copy(expense = expense + row.amount)
        TYPE_INCOME -> copy(income = income + row.amount)
        else -> this
    }

    companion object {
        const val TYPE_EXPENSE = "expense"
        const val TYPE_INCOME = "income"
        val ZERO = TypeSums(0.0, 0.0)
    }
}

/** Sums of one calendar month. */
data class MonthSums(val month: YearMonth, val sums: TypeSums)

fun <T : TypedAmount> Iterable<T>.typeSums(): TypeSums = fold(TypeSums.ZERO) { acc, row -> acc + row }

fun monthsBetween(firstMonth: YearMonth, lastMonth: YearMonth): List<YearMonth> {
    require(!firstMonth.isAfter(lastMonth)) { "firstMonth must be <= lastMonth" }
    return generateSequence(firstMonth) { if (it < lastMonth) it.plusMonths(1) else null }.toList()
}

/**
 * Sums per calendar month in [zone], oldest first. Every month from [firstMonth] to [lastMonth]
 * is present, with zeros when nothing happened in it; rows outside the window are ignored.
 */
fun Iterable<TransactionAmountRow>.sumByMonth(
    firstMonth: YearMonth,
    lastMonth: YearMonth,
    zone: ZoneId
): List<MonthSums> {
    val byMonth = HashMap<YearMonth, TypeSums>()
    for (row in this) {
        val month = YearMonth.from(Instant.ofEpochMilli(row.createdAt).atZone(zone))
        if (month < firstMonth || month > lastMonth) continue
        byMonth[month] = (byMonth[month] ?: TypeSums.ZERO) + row
    }
    return monthsBetween(firstMonth, lastMonth).map { MonthSums(it, byMonth[it] ?: TypeSums.ZERO) }
}
