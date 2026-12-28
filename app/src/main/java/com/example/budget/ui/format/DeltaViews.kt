package com.example.budget.ui.format

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.example.budget.R
import com.example.budget.format.deltaText
import com.example.budget.format.percentChange

/**
 * Shows the change against the previous period next to a total: "▲ 8%", green when the growth is
 * good for the user (income up, expenses down) and red otherwise. Hidden when there is nothing to
 * compare with. [subjectRes] names the total for screen readers, e.g. `R.string.expense`.
 */
fun TextView.bindPercentDelta(
    current: Double,
    previous: Double,
    growthIsGood: Boolean,
    @StringRes subjectRes: Int? = null
) {
    val change = percentChange(current, previous)
    val text = deltaText(change)
    if (change == null || text == null) {
        visibility = View.GONE
        return
    }
    visibility = View.VISIBLE
    this.text = text
    setTextColor(
        ContextCompat.getColor(
            context,
            when {
                change == 0L -> R.color.budget_text_secondary
                (change > 0) == growthIsGood -> R.color.budget_income_bar
                else -> R.color.budget_expense_bar
            }
        )
    )
    if (subjectRes != null) {
        val subject = context.getString(subjectRes)
        contentDescription = when {
            change > 0 -> context.getString(R.string.delta_a11y_up, subject, change)
            change < 0 -> context.getString(R.string.delta_a11y_down, subject, -change)
            else -> context.getString(R.string.delta_a11y_flat, subject)
        }
    }
}
