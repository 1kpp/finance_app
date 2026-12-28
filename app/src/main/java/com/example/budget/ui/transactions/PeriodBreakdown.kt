package com.example.budget.ui.transactions

import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.stats.categoryLabel
import com.example.budget.format.shareText

enum class BreakdownSection {
    EXPENSE_CATEGORY,
    INCOME_CATEGORY,
    EXPENSE_TAG,
    INCOME_TAG
}

data class BreakdownSlice(
    val label: String,
    val amount: Double,
    val share: Double
)

data class PeriodBreakdown(
    val expensesByCategory: List<BreakdownSlice>,
    val incomeByCategory: List<BreakdownSlice>,
    val expensesByTag: List<BreakdownSlice>,
    val incomeByTag: List<BreakdownSlice>
) {
    companion object {
        val EMPTY = PeriodBreakdown(emptyList(), emptyList(), emptyList(), emptyList())

        fun from(
            rows: List<TransactionDayRow>,
            noCategoryLabel: String,
            noTagLabel: String
        ): PeriodBreakdown {
            val expenses = rows.filter { it.type == "expense" }
            val income = rows.filter { it.type == "income" }
            return PeriodBreakdown(
                expensesByCategory = slices(expenses) { it.categoryLabel(noCategoryLabel) },
                incomeByCategory = slices(income) { it.categoryLabel(noCategoryLabel) },
                expensesByTag = slices(expenses) { tagLabel(it, noTagLabel) },
                incomeByTag = slices(income) { tagLabel(it, noTagLabel) }
            )
        }

        private fun slices(
            rows: List<TransactionDayRow>,
            labelOf: (TransactionDayRow) -> String
        ): List<BreakdownSlice> {
            if (rows.isEmpty()) return emptyList()
            val sums = linkedMapOf<String, Double>()
            for (row in rows) {
                val label = labelOf(row)
                sums[label] = (sums[label] ?: 0.0) + row.amount
            }
            val total = sums.values.sum()
            if (total <= 0.0) return emptyList()
            return sums.map { (label, amount) ->
                BreakdownSlice(label, amount, amount / total)
            }.sortedWith(compareByDescending<BreakdownSlice> { it.amount }.thenBy { it.label })
        }
    }
}

fun transactionsForBreakdownSlice(
    rows: List<TransactionDayRow>,
    section: BreakdownSection,
    label: String,
    noCategoryLabel: String,
    noTagLabel: String
): List<TransactionDayRow> {
    val type = when (section) {
        BreakdownSection.EXPENSE_CATEGORY, BreakdownSection.EXPENSE_TAG -> "expense"
        BreakdownSection.INCOME_CATEGORY, BreakdownSection.INCOME_TAG -> "income"
    }
    val byCategory = section == BreakdownSection.EXPENSE_CATEGORY || section == BreakdownSection.INCOME_CATEGORY
    return rows.asSequence()
        .filter { it.type == type }
        .filter { row ->
            val rowLabel = if (byCategory) {
                row.categoryLabel(noCategoryLabel)
            } else {
                tagLabel(row, noTagLabel)
            }
            rowLabel == label
        }
        .sortedWith(
            compareByDescending<TransactionDayRow> { it.amount }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
        )
        .toList()
}

private fun tagLabel(row: TransactionDayRow, fallback: String): String {
    return row.tagName?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
}

fun formatBreakdownShare(share: Double): String = shareText(share, 1.0)
