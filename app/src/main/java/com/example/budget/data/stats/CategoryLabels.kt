package com.example.budget.data.stats

import com.example.budget.data.db.TransactionDayRow

/** Category name to show in statistics: the stored one, or [fallback] when it is missing or blank. */
internal fun TransactionDayRow.categoryLabel(fallback: String): String =
    category?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
