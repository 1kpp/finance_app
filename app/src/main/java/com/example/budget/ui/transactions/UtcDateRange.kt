package com.example.budget.ui.transactions

import java.time.LocalDate

/** Inclusive UTC calendar range (same convention as [com.example.budget.data.FinanceRepository]). */
data class UtcDateRange(val startInclusive: LocalDate, val endInclusive: LocalDate) {
    init {
        require(!startInclusive.isAfter(endInclusive)) { "start must be <= end" }
    }
}
