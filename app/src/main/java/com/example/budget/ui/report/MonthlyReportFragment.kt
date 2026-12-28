package com.example.budget.ui.report

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.data.stats.MonthReport
import com.example.budget.data.stats.MonthReportText
import com.example.budget.data.stats.ReportWording
import com.example.budget.data.stats.TypeSums
import com.example.budget.databinding.FragmentMonthReportBinding
import com.example.budget.databinding.ItemReportRowBinding
import com.example.budget.format.MoneyFormat
import com.example.budget.format.shareText
import com.example.budget.ui.format.HeroTotals
import com.example.budget.ui.format.bindHero
import com.example.budget.ui.format.bindPercentDelta
import com.example.budget.ui.transactions.PeriodLabels
import com.google.android.material.snackbar.Snackbar
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** Report for one finished month as a screen, with the same report as text for sharing. */
class MonthlyReportFragment : Fragment() {

    private var _binding: FragmentMonthReportBinding? = null
    private val binding get() = _binding!!

    private val repository get() = (requireActivity().application as BudgetApplication).repository

    /** Month on the screen: the last finished one, unless the screen was opened for another. */
    private var month: YearMonth = lastFinishedMonth()

    /** Text sent by [shareReport]. */
    private var shareableText: String? = null

    private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale("ru", "RU"))

    /** One line of a report section. */
    private data class ReportRow(
        val title: String,
        val subtitle: String?,
        val amount: String,
        val amountIsExpense: Boolean,
        /** Change against the previous month; null when the row has none. */
        val current: Double?,
        val previous: Double?,
        val growthIsGood: Boolean
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMonthReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // The saved state wins: it is where the user stopped browsing before the screen was recreated.
        for (source in listOf(savedInstanceState?.getString(STATE_MONTH), arguments?.getString(ARG_YEAR_MONTH))) {
            source?.let { runCatching { YearMonth.parse(it) }.getOrNull()?.let { month = it } }
        }
        binding.buttonPrevMonth.setOnClickListener { showMonth(month.minusMonths(1)) }
        binding.buttonNextMonth.setOnClickListener { showMonth(month.plusMonths(1)) }
        binding.buttonShare.setOnClickListener { shareReport() }
        showMonth(month)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_MONTH, month.toString())
    }

    private fun showMonth(target: YearMonth) {
        month = target
        shareableText = null
        binding.buttonShare.isEnabled = false
        binding.reportTitle.text = PeriodLabels.month(target)
        // Only finished months have a report, so the last one is as far right as it goes.
        binding.buttonNextMonth.visibility = if (target < lastFinishedMonth()) View.VISIBLE else View.INVISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val report = repository.monthlyReport(target, getString(R.string.stats_no_category))
                // A slower load of a month the user has already stepped away from must not win.
                if (month != target) return@launch
                val text = MonthReportText.build(report, wording())
                shareableText = text
                render(report)
                binding.buttonShare.isEnabled = !report.isEmpty
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    e.message ?: getString(R.string.backup_error_generic),
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun render(report: MonthReport) {
        val hasExpenses = report.expensesByCategory.isNotEmpty()
        val hasIncome = report.incomesByCategory.isNotEmpty()
        val hasLargest = report.largestExpenses.isNotEmpty()
        binding.hero.root.visibility = if (report.isEmpty) View.GONE else View.VISIBLE
        binding.reportExpenseCard.visibility = if (hasExpenses) View.VISIBLE else View.GONE
        binding.reportIncomeCard.visibility = if (hasIncome) View.VISIBLE else View.GONE
        binding.reportLargestCard.visibility = if (hasLargest) View.VISIBLE else View.GONE
        binding.reportEmpty.visibility = if (report.isEmpty) View.VISIBLE else View.GONE
        if (report.isEmpty) return

        val operations = report.expenseCount + report.incomeCount
        binding.hero.bindHero(
            HeroTotals(
                label = getString(R.string.hero_balance_named, PeriodLabels.monthInSentence(report.month)),
                expense = report.expense,
                income = report.income,
                previous = TypeSums(report.previousExpense, report.previousIncome),
                comparisonCaption = getString(R.string.hero_comparison_month),
                note = resources.getQuantityString(R.plurals.operations_count, operations, operations)
            )
        )
        bindRows(
            binding.reportExpenseRows,
            report.expensesByCategory.map {
                ReportRow(
                    title = it.name,
                    subtitle = shareText(it.amount, report.expense),
                    amount = "${MoneyFormat.format(it.amount)} ₽",
                    amountIsExpense = false,
                    current = it.amount,
                    previous = it.previousAmount,
                    growthIsGood = false
                )
            }
        )
        bindRows(
            binding.reportIncomeRows,
            report.incomesByCategory.map {
                ReportRow(
                    title = it.name,
                    subtitle = shareText(it.amount, report.income),
                    amount = "${MoneyFormat.format(it.amount)} ₽",
                    amountIsExpense = false,
                    current = it.amount,
                    previous = it.previousAmount,
                    growthIsGood = true
                )
            }
        )
        bindRows(
            binding.reportLargestRows,
            report.largestExpenses.map {
                ReportRow(
                    // Days are named in the zone the months are counted in, so a day stays inside its month.
                    title = listOfNotNull(it.category ?: getString(R.string.stats_no_category), it.description)
                        .joinToString(" · "),
                    subtitle = Instant.ofEpochMilli(it.createdAt).atZone(ZoneOffset.UTC).format(dayFormatter),
                    amount = getString(R.string.money_expense, MoneyFormat.format(it.amount)),
                    amountIsExpense = true,
                    current = null,
                    previous = null,
                    growthIsGood = false
                )
            }
        )
    }

    private fun bindRows(container: LinearLayout, rows: List<ReportRow>) {
        container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        val neutral = ContextCompat.getColor(requireContext(), R.color.budget_on_background)
        val expense = ContextCompat.getColor(requireContext(), R.color.budget_expense_bar)
        for ((index, row) in rows.withIndex()) {
            val item = ItemReportRowBinding.inflate(inflater, container, false)
            item.rowDivider.visibility = if (index == 0) View.GONE else View.VISIBLE
            item.rowTitle.text = row.title
            item.rowSubtitle.text = row.subtitle
            item.rowSubtitle.visibility = if (row.subtitle == null) View.GONE else View.VISIBLE
            item.rowAmount.text = row.amount
            item.rowAmount.setTextColor(if (row.amountIsExpense) expense else neutral)
            if (row.current != null && row.previous != null) {
                item.rowDelta.bindPercentDelta(row.current, row.previous, growthIsGood = row.growthIsGood)
            } else {
                item.rowDelta.visibility = View.GONE
            }
            container.addView(item.root)
        }
    }

    private fun wording(): ReportWording = ReportWording(
        title = getString(R.string.report_wording_title, PeriodLabels.monthInSentence(month)),
        expenses = getString(R.string.report_wording_expenses),
        income = getString(R.string.report_wording_income),
        balance = getString(R.string.report_wording_balance),
        operations = getString(R.string.report_wording_operations),
        versusPrevious = getString(R.string.report_versus_previous),
        expensesByCategory = getString(R.string.report_wording_expenses_by_category),
        incomesByCategory = getString(R.string.report_wording_incomes_by_category),
        largestExpenses = getString(R.string.report_wording_largest),
        empty = getString(R.string.report_wording_empty),
        noCategory = getString(R.string.stats_no_category),
        formatDate = { millis -> Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).format(dayFormatter) }
    )

    private fun shareReport() {
        val text = shareableText ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, getString(R.string.report_share)))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_YEAR_MONTH = "yearMonth"
        private const val STATE_MONTH = "month"

        /** Months are counted in UTC, the same way the data layer does. */
        private fun lastFinishedMonth(): YearMonth = YearMonth.now(ZoneOffset.UTC).minusMonths(1)
    }
}
