package com.example.budget.ui.format

import android.view.View
import com.example.budget.R
import com.example.budget.data.stats.TypeSums
import com.example.budget.databinding.ViewHeroBinding
import com.example.budget.format.MoneyFormat

/** Numbers shown in the summary card on top of a screen. */
data class HeroTotals(
    val label: String,
    val expense: Double,
    val income: Double,
    /** Same numbers for the previous period; null when there is nothing to compare with. */
    val previous: TypeSums? = null,
    /** What the changes are measured against, e.g. «сравнение с прошлым месяцем». */
    val comparisonCaption: String? = null,
    /** Optional last line, e.g. the number of operations. */
    val note: String? = null
)

fun ViewHeroBinding.bindHero(totals: HeroTotals) {
    val context = root.context
    heroLabel.text = totals.label
    heroBalance.text = "${MoneyFormat.formatSigned(totals.income - totals.expense)} ₽"
    // A signed zero is noise: "0,00 ₽" reads better than "−0,00 ₽".
    heroExpense.text = signedAmount(context, R.string.money_expense, totals.expense)
    heroIncome.text = signedAmount(context, R.string.money_income, totals.income)

    val previous = totals.previous ?: TypeSums.ZERO
    heroDeltaExpense.bindPercentDelta(totals.expense, previous.expense, growthIsGood = false, R.string.expense)
    heroDeltaIncome.bindPercentDelta(totals.income, previous.income, growthIsGood = true, R.string.income)

    val comparable = previous.expense > 0.0 || previous.income > 0.0
    heroComparison.text = totals.comparisonCaption
    heroComparison.visibility = if (comparable && !totals.comparisonCaption.isNullOrEmpty()) {
        View.VISIBLE
    } else {
        View.GONE
    }
    heroNote.text = totals.note
    heroNote.visibility = if (totals.note.isNullOrEmpty()) View.GONE else View.VISIBLE
}

/** "+1 000,00 ₽" or "−1 000,00 ₽" for a non-zero amount; zero has no sign. */
fun signedAmount(context: android.content.Context, expenseRes: Int, incomeRes: Int, ...)?
`` Lump: place helper differently