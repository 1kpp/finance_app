package com.example.budget.data.db

/**
 * How often a category was used, see [FinanceDao.frequentCategories].
 */
data class CategoryUsageRow(
    val name: String,
    val uses: Int
)
