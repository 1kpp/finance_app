package com.example.budget.data.stats

import com.example.budget.data.db.TransactionDayRow
import com.example.budget.format.MoneyFormat
import com.example.budget.format.deltaText
import com.example.budget.format.percentChange
import com.example.budget.format.shareText
import java.time.YearMonth

/** Money spent or received in one category during the reported month, with the same for the month before. */
data class CategoryTotal(
    val name: String,
    val amount: Double,
    val count: Int,
    val previousAmount: Double
)

data class LargestExpense(
    val amount: Double,
    val category: String?,
    val description: String?,
    val createdAt: Long
)

data class MonthReport(
    val month: YearMonth,
    val expense: Double,
    val income: Double,
    val previousExpense: Double,
    val previousIncome: Double,
    val expenseCount: Int,
    val incomeCount: Int,
    val expensesByCategory: List<CategoryTotal>,
    val incomesByCategory: List<CategoryTotal>,
    val largestExpenses: List<LargestExpense>
) {
    val balance: Double get() = income - expense
    val isEmpty: Boolean get() = expenseCount + incomeCount == 0
}

object MonthReportBuilder {
    const val LARGEST_COUNT = 5

    /** Folds one month of operations into a report; [previousRows] is the same for the month before it. */
    fun build(
        month: YearMonth,
        rows: List<TransactionDayRow>,
        previousRows: List<TransactionDayRow>,
        noCategoryLabel: String
    ): MonthReport {
        val expenses = rows.filter { it.type == TypeSums.TYPE_EXPENSE }
        val income = rows.filter { it.type == TypeSums.TYPE_INCOME }
        val previousExpenses = previousRows.filter { it.type == TypeSums.TYPE_EXPENSE }
        val previousIncome = previousRows.filter { it.type == TypeSums.TYPE_INCOME }
        return MonthReport(
            month = month,
            expense = expenses.sumOf { it.amount },
            income = income.sumOf { it.amount },
            previousExpense = previousExpenses.sumOf { it.amount },
            previousIncome = previousIncome.sumOf { it.amount },
            expenseCount = expenses.size,
            incomeCount = income.size,
            expensesByCategory = byCategory(expenses, previousExpenses, noCategoryLabel),
            incomesByCategory = byCategory(income, previousIncome, noCategoryLabel),
            largestExpenses = expenses
                .sortedWith(
                    compareByDescending<TransactionDayRow> { it.amount }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.id }
                )
                .take(LARGEST_COUNT)
                .map {
                    LargestExpense(
                        amount = it.amount,
                        category = it.category?.trim()?.takeIf(String::isNotEmpty),
                        description = it.description?.trim()?.takeIf(String::isNotEmpty),
                        createdAt = it.createdAt
                    )
                }
        )
    }

    private class CategoryAccumulator {
        var amount = 0.0
        var count = 0
        var previousAmount = 0.0
    }

    /** Categories of this month, biggest first; the month before only contributes [CategoryTotal.previousAmount]. */
    private fun byCategory(
        rows: List<TransactionDayRow>,
        previousRows: List<TransactionDayRow>,
        noCategoryLabel: String
    ): List<CategoryTotal> {
        val accumulators = LinkedHashMap<String, CategoryAccumulator>()
        for (row in rows) {
            val acc = accumulators.getOrPut(row.categoryLabel(noCategoryLabel)) { CategoryAccumulator() }
            acc.amount += row.amount
            acc.count++
        }
        for (row in previousRows) {
            accumulators.getOrPut(row.categoryLabel(noCategoryLabel)) { CategoryAccumulator() }.previousAmount += row.amount
        }
        return accumulators
            .filterValues { it.count > 0 }
            .map { (name, acc) -> CategoryTotal(name, acc.amount, acc.count, acc.previousAmount) }
            .sortedWith(compareByDescending<CategoryTotal> { it.amount }.thenBy { it.name })
    }
}

/** Strings the shareable report text is made of; the UI passes them from resources. */
data class ReportWording(
    /** «Отчёт за ноябрь 2026» */
    val title: String,
    val expenses: String,
    val income: String,
    val balance: String,
    val operations: String,
    /** «к прошлому месяцу», printed right after a delta */
    val versusPrevious: String,
    val expensesByCategory: String,
    val incomesByCategory: String,
    val largestExpenses: String,
    val empty: String,
    val noCategory: String,
    val formatDate: (epochMillis: Long) -> String
)

object MonthReportText {

    fun build(report: MonthReport, wording: ReportWording): String {
        if (report.isEmpty) return wording.title + "\n\n" + wording.empty
        return buildString {
            append(wording.title).append("\n\n")
            append(totalLine(wording.expenses, report.expense, report.previousExpense, wording)).append('\n')
            append(totalLine(wording.income, report.income, report.previousIncome, wording)).append('\n')
            append(wording.balance).append(": ").append(MoneyFormat.formatSigned(report.balance)).append(" ₽\n")
            append(wording.operations).append(": ").append(report.expenseCount + report.incomeCount)
            if (report.expensesByCategory.isNotEmpty()) {
                append("\n\n").append(wording.expensesByCategory).append(':')
                appendCategories(report.expensesByCategory, report.expense)
            }
            if (report.incomesByCategory.isNotEmpty()) {
                append("\n\n").append(wording.incomesByCategory).append(':')
                appendCategories(report.incomesByCategory, report.income)
            }
            if (report.largestExpenses.isNotEmpty()) {
                append("\n\n").append(wording.largestExpenses).append(':')
                report.largestExpenses.forEachIndexed { index, expense ->
                    append('\n').append(index + 1).append(". ").append(MoneyFormat.format(expense.amount)).append(" ₽ — ")
                        .append(expense.category ?: wording.noCategory)
                    expense.description?.let { append(", ").append(it) }
                    append(", ").append(wording.formatDate(expense.createdAt))
                }
            }
        }
    }

    private fun totalLine(label: String, amount: Double, previousAmount: Double, wording: ReportWording): String {
        val delta = deltaText(percentChange(amount, previousAmount))
        val comparison = if (delta == null) "" else " ($delta ${wording.versusPrevious})"
        return "$label: ${MoneyFormat.format(amount)} ₽$comparison"
    }

    private fun StringBuilder.appendCategories(categories: List<CategoryTotal>, total: Double) {
        for ((index, category) in categories.withIndex()) {
            val delta = deltaText(percentChange(category.amount, category.previousAmount))
            append('\n').append(index + 1).append(". ").append(category.name)
                .append(" — ").append(MoneyFormat.format(category.amount)).append(" ₽ (")
                .append(shareText(category.amount, total))
            if (delta != null) append(", ").append(delta)
            append(')')
        }
    }
}
