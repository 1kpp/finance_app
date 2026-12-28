package com.example.budget.data.stats

import com.example.budget.data.db.TransactionDayRow
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthReportTest {

    private fun row(
        type: String,
        amount: Double,
        category: String? = "Еда",
        description: String? = null,
        createdAt: Long = 0
    ) = TransactionDayRow(
        id = createdAt, userId = 1, tagId = null, amount = amount, type = type,
        category = category, description = description, createdAt = createdAt, tagName = null
    )

    private fun millis(month: Int, day: Int, hour: Int = 12) =
        YearMonth.of(2026, month).atDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() +
            hour * 3600_000

    private val noCategory = "Без категории"

    @Test
    fun build_totalsAndCounts() {
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11),
            rows = listOf(
                row("expense", 100.0, "Продукты"),
                row("expense", 250.0, "Такси"),
                row("income", 1000.0, "Зарплата")
            ),
            previousRows = listOf(row("expense", 500.0, "Продукты"), row("income", 800.0, "Зарплата")),
            noCategoryLabel = noCategory
        )
        assertEquals(350.0, report.expense, 0.0001)
        assertEquals(1000.0, report.income, 0.0001)
        assertEquals(650.0, report.balance, 0.0001)
        assertEquals(3, report.expenseCount + report.incomeCount)
        assertEquals(500.0, report.previousExpense, 0.0001)
        assertEquals(800.0, report.previousIncome, 0.0001)
        assertFalse(report.isEmpty)
    }

    @Test
    fun build_categoriesSortedByAmount_withPreviousDeltas() {
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11),
            rows = listOf(
                row("expense", 100.0, "Продукты"),
                row("expense", 250.0, "Такси"),
                row("expense", 40.0, null)
            ),
            previousRows = listOf(row("expense", 900.0, "Такси")),
            noCategoryLabel = noCategory
        )
        val names = report.expensesByCategory.map { it.name }
        assertEquals(listOf("Такси", "Продукты", noCategory), names)
        assertEquals(900.0, report.expensesByCategory[0].previousAmount, 0.0001)
        assertEquals(0.0, report.expensesByCategory[1].previousAmount, 0.0001)
        assertEquals(1, report.expensesByCategory[0].count)
    }

    @Test
    fun build_largestExpenses_cappedAndSorted() {
        val rows = (1..8).map { i ->
            row("expense", i * 10.0, "К$i", description = "описание $i", createdAt = millis(11, i))
        }
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11), rows = rows, previousRows = emptyList(),
            noCategoryLabel = noCategory
        )
        assertEquals(MonthReportBuilder.LARGEST_COUNT, report.largestExpenses.size)
        assertTrue(report.largestExpenses[0].amount > report.largestExpenses[1].amount)
        assertEquals(80.0, report.largestExpenses[0].amount, 0.0001)
        assertEquals("описание 8", report.largestExpenses[0].description)
    }

    @Test
    fun build_emptyMonth() {
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11), rows = emptyList(),
            previousRows = listOf(row("expense", 100.0)), noCategoryLabel = noCategory
        )
        assertTrue(report.isEmpty)
        assertTrue(report.expensesByCategory.isEmpty())
    }

    @Test
    fun text_fullReport() {
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11),
            rows = listOf(
                row("expense", 100.0, "Продукты", createdAt = millis(11, 3)),
                row("income", 1000.0, "Зарплата")
            ),
            previousRows = listOf(row("expense", 90.0, "Продукты")),
            noCategoryLabel = noCategory
        )
        val text = MonthReportText.build(report, fakeWording())
        // \n normalised to spaces for stable assertions
        val flat = text.replace("\n", " ")
        assertTrue(flat.contains("Отчёт за ноябрь 2026"))
        assertTrue(flat.contains("Расходы: 100,00 ₽ (▲ 11% к прошлому месяцу)"))
        assertTrue(flat.contains("Доходы: 1\u00A0000,00 ₽"))
        assertTrue(flat.contains("Баланс: +900,00 ₽"))
        assertTrue(flat.contains("Операций: 2"))
        assertTrue(flat.contains("1. Продукты — 100,00 ₽ (100%, ▲ 11%)"))
        assertTrue(flat.contains("1. Зарплата — 1\u00A0000,00 ₽ (100%)"))
        assertTrue(text.contains("Крупнейшие расходы:"))
        assertTrue(text.contains("100,00 ₽ — Продукты, 3 ноября"))
    }

    @Test
    fun text_emptyMonth() {
        val report = MonthReportBuilder.build(
            month = YearMonth.of(2026, 11), rows = emptyList(), previousRows = emptyList(),
            noCategoryLabel = noCategory
        )
        assertEquals("Отчёт за ноябрь 2026\n\nПусто", MonthReportText.build(report, fakeWording()))
    }

    private fun fakeWording() = ReportWording(
        title = "Отчёт за ноябрь 2026",
        expenses = "Расходы",
        income = "Доходы",
        balance = "Баланс",
        operations = "Операций",
        versusPrevious = "к прошлому месяцу",
        expensesByCategory = "Расходы по категориям",
        incomesByCategory = "Доходы по категориям",
        largestExpenses = "Крупнейшие расходы",
        empty = "Пусто",
        noCategory = noCategory,
        formatDate = { "3 ноября" }
    )
}
