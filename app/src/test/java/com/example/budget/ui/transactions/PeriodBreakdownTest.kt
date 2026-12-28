package com.example.budget.ui.transactions

import com.example.budget.data.db.TransactionDayRow
import com.example.budget.format.MoneyFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodBreakdownTest {

    @Test
    fun expensesByCategory_sumsAndShare() {
        val breakdown = PeriodBreakdown.from(
            listOf(
                row(type = "expense", amount = 30.0, category = "Еда"),
                row(type = "expense", amount = 70.0, category = "Еда"),
                row(type = "expense", amount = 300.0, category = "Такси"),
                row(type = "income", amount = 500.0, category = "Еда")
            ),
            noCategoryLabel = "Без категории",
            noTagLabel = "Без тега"
        )

        assertEquals(listOf("Такси", "Еда"), breakdown.expensesByCategory.map { it.label })
        assertEquals(300.0, breakdown.expensesByCategory[0].amount, 0.001)
        assertEquals(0.75, breakdown.expensesByCategory[0].share, 0.001)
        assertEquals(100.0, breakdown.expensesByCategory[1].amount, 0.001)
        assertEquals(0.25, breakdown.expensesByCategory[1].share, 0.001)
        assertEquals(1, breakdown.incomeByCategory.size)
        assertEquals(1.0, breakdown.incomeByCategory[0].share, 0.001)
    }

    @Test
    fun blankCategoryAndTag_useFallbacks() {
        val breakdown = PeriodBreakdown.from(
            listOf(
                row(type = "expense", amount = 10.0, category = "  ", tagName = null),
                row(type = "income", amount = 5.0, category = null, tagName = "  ")
            ),
            noCategoryLabel = "Без категории",
            noTagLabel = "Без тега"
        )

        assertEquals("Без категории", breakdown.expensesByCategory.single().label)
        assertEquals("Без тега", breakdown.expensesByTag.single().label)
        assertEquals("Без категории", breakdown.incomeByCategory.single().label)
        assertEquals("Без тега", breakdown.incomeByTag.single().label)
    }

    @Test
    fun tags_areSplitByType() {
        val breakdown = PeriodBreakdown.from(
            listOf(
                row(type = "expense", amount = 25.0, tagName = "Работа"),
                row(type = "expense", amount = 75.0, tagName = "Дом"),
                row(type = "income", amount = 40.0, tagName = "Работа")
            ),
            noCategoryLabel = "Без категории",
            noTagLabel = "Без тега"
        )

        assertEquals("Дом", breakdown.expensesByTag[0].label)
        assertEquals(0.75, breakdown.expensesByTag[0].share, 0.001)
        assertEquals("Работа", breakdown.incomeByTag.single().label)
        assertEquals(1.0, breakdown.incomeByTag.single().share, 0.001)
    }

    @Test
    fun emptyPeriod_hasNoSlices() {
        val breakdown = PeriodBreakdown.from(emptyList(), "Без категории", "Без тега")
        assertEquals(PeriodBreakdown.EMPTY, breakdown)
    }

    @Test
    fun formatShare_roundsAndKeepsTinySlice() {
        assertEquals("40%", formatBreakdownShare(0.4))
        assertEquals("100%", formatBreakdownShare(1.0))
        assertEquals("<1%", formatBreakdownShare(0.004))
        assertEquals("1\u00A0234,50", MoneyFormat.format(1234.5))
        assertTrue(MoneyFormat.format(1234.5).contains(","))
    }

    private fun row(
        type: String,
        amount: Double,
        category: String? = "Еда",
        tagName: String? = null,
        id: Long = 1,
        createdAt: Long = 0L
    ) = TransactionDayRow(
        id = id,
        userId = 1,
        tagId = if (tagName == null) null else 1,
        amount = amount,
        type = type,
        category = category,
        description = null,
        createdAt = createdAt,
        tagName = tagName
    )

    @Test
    fun sliceTransactions_matchLabelAndSortByAmount() {
        val rows = listOf(
            row(id = 1, type = "expense", amount = 10.0, category = "Еда", createdAt = 3),
            row(id = 2, type = "expense", amount = 50.0, category = "Еда", createdAt = 1),
            row(id = 3, type = "expense", amount = 50.0, category = "Еда", createdAt = 9),
            row(id = 4, type = "expense", amount = 80.0, category = "Такси", tagName = "Поезд"),
            row(id = 5, type = "income", amount = 500.0, category = "Еда", tagName = "Поезд"),
            row(id = 6, type = "expense", amount = 7.0, category = "  ", tagName = null)
        )

        val food = transactionsForBreakdownSlice(
            rows,
            BreakdownSection.EXPENSE_CATEGORY,
            "Еда",
            "Без категории",
            "Без тега"
        )
        assertEquals(listOf(3L, 2L, 1L), food.map { it.id })

        val uncategorized = transactionsForBreakdownSlice(
            rows,
            BreakdownSection.EXPENSE_CATEGORY,
            "Без категории",
            "Без категории",
            "Без тега"
        )
        assertEquals(listOf(6L), uncategorized.map { it.id })

        val trip = transactionsForBreakdownSlice(
            rows,
            BreakdownSection.EXPENSE_TAG,
            "Поезд",
            "Без категории",
            "Без тега"
        )
        assertEquals(listOf(4L), trip.map { it.id })
    }
}
