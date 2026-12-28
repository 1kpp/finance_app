package com.example.budget.ui.report

import android.content.Context
import com.example.budget.data.stats.MonthSums
import java.time.YearMonth

/** Remembers which finished month the report prompt was already shown for. */
class ReportPromptStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The month ("2026-11") the prompt was last opened or dismissed for, or null. */
    val seenMonth: String? get() = prefs.getString(KEY_SEEN_MONTH, null)

    fun markSeen(month: YearMonth) {
        prefs.edit().putString(KEY_SEEN_MONTH, month.toString()).apply()
    }

    private companion object {
        const val PREFS = "monthly_report"
        const val KEY_SEEN_MONTH = "seen_month"
    }
}

/**
 * The finished month whose report should be offered just once: the previous one, if it has
 * operations and the user has not opened or dismissed its prompt yet.
 */
fun reportPromptMonth(currentMonth: YearMonth, monthSums: List<MonthSums>, seenMonth: String?): YearMonth? {
    val previous = currentMonth.minusMonths(1)
    val hasOperations = monthSums.any {
        it.month == previous && (it.sums.expense > 0.0 || it.sums.income > 0.0)
    }
    return if (hasOperations && seenMonth != previous.toString()) previous else null
}
