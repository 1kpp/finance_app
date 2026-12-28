package com.example.budget.ui.transactions

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.stats.MonthSums
import com.example.budget.data.stats.TypeSums
import com.example.budget.databinding.FragmentTransactionsBinding
import com.example.budget.databinding.ItemBreakdownSliceBinding
import com.example.budget.databinding.ItemMonthRowBinding
import com.example.budget.format.MoneyFormat
import com.example.budget.ui.FinanceViewModelFactory
import com.example.budget.ui.add.AddTransactionFragment
import com.example.budget.data.stats.savingsPercent
import com.example.budget.ui.format.HeroTotals
import com.example.budget.ui.format.bindHero
import com.example.budget.ui.report.MonthlyReportFragment
import com.google.android.material.color.MaterialColors
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TransactionsViewModel by viewModels {
        val app = requireActivity().application as BudgetApplication
        FinanceViewModelFactory(app, app.repository)
    }

    private lateinit var transactionAdapter: TransactionAdapter

    private var openBreakdown: BreakdownSection? = null
    private var monthsBreakdownOpen = false
    /** Category or tag whose operations are listed instead of the breakdowns, or null. */
    private var openSlice: OpenSlice? = null
    private var scrollSliceToTop = false
    private var latestTransactions: List<TransactionDayRow> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        transactionAdapter = TransactionAdapter(
            onRowClick = { row -> openEdit(row) },
            onDeleteClick = { row -> confirmDeleteTransaction(row) }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = transactionAdapter

        binding.buttonPickPeriod.setOnClickListener { showDateRangePicker() }
        binding.buttonPrevPeriod.setOnClickListener { viewModel.stepBack() }
        binding.buttonNextPeriod.setOnClickListener { viewModel.stepForward() }
        binding.chipToday.setOnClickListener { viewModel.setTodayUtc() }
        binding.chipSevenDays.setOnClickListener { viewModel.setLastSevenDaysUtc() }
        binding.chipMonth.setOnClickListener { viewModel.setCurrentMonthUtc() }
        binding.chipPrevMonth.setOnClickListener { viewModel.setPreviousMonthUtc() }
        binding.segSummary.setOnClickListener {
            openSlice = null
            viewModel.showSummary()
        }
        binding.segTransactions.setOnClickListener {
            openSlice = null
            viewModel.showTransactions()
        }
        binding.statsExpenseCategoryTitle.setOnClickListener { toggleBreakdown(BreakdownSection.EXPENSE_CATEGORY) }
        binding.statsIncomeCategoryTitle.setOnClickListener { toggleBreakdown(BreakdownSection.INCOME_CATEGORY) }
        binding.statsExpenseTagTitle.setOnClickListener { toggleBreakdown(BreakdownSection.EXPENSE_TAG) }
        binding.statsIncomeTagTitle.setOnClickListener { toggleBreakdown(BreakdownSection.INCOME_TAG) }
        binding.statsMonthsTitle.setOnClickListener { toggleMonthsBreakdown() }
        binding.sliceTransactionsBack.setOnClickListener { closeSliceTransactions() }
        binding.buttonOpenReport.setOnClickListener { openReportPrompt() }
        binding.buttonDismissReport.setOnClickListener { viewModel.dismissReportPrompt() }

        viewModel.selectedRange.observe(viewLifecycleOwner) { range ->
            binding.dayLabel.text = PeriodLabels.range(range)
            openBreakdown = null
            monthsBreakdownOpen = false
            openSlice = null
            highlightPeriodChip(range)
            applyOpenBreakdown()
            renderHero()
            applyScreenMode()
        }
        viewModel.periodTotals.observe(viewLifecycleOwner) { totals ->
            renderHero()
            binding.savings.text = totals.savingsPercent?.let { getString(R.string.savings_rate, it) }
                ?: getString(R.string.no_income)
        }
        binding.yearToggle.isChecked = viewModel.showYear
        binding.yearToggle.setOnCheckedChangeListener { _, checked ->
            viewModel.showYear = checked
            bindTrend(viewModel.monthDynamics.value.orEmpty())
        }
        viewModel.spendingPace.observe(viewLifecycleOwner) { pace ->
            val days = minOf(pace.current.size, pace.previous.size)
            binding.paceTitle.text = getString(R.string.pace_title, PeriodLabels.month(pace.month))
            binding.paceChart.show(
                (1..maxOf(pace.month.lengthOfMonth(), pace.previous.size)).map { it.toString() },
                listOf(PeriodLabels.monthName(pace.month.minusMonths(1)), PeriodLabels.monthName(pace.month)),
                listOf(pace.previous, pace.current), true
            )
            binding.paceDetail.text = if (days == 0) "" else getString(
                R.string.pace_detail, days, MoneyFormat.format(pace.current[days - 1]),
                MoneyFormat.format(pace.previous[days - 1])
            )
        }
        viewModel.canStepForward.observe(viewLifecycleOwner) { can ->
            binding.buttonNextPeriod.visibility = if (can) View.VISIBLE else View.INVISIBLE
        }
        viewModel.monthDynamics.observe(viewLifecycleOwner) { bindMonths(it) }
        viewModel.reportPromptMonth.observe(viewLifecycleOwner) { month ->
            if (month == null) {
                binding.reportBanner.visibility = View.GONE
            } else {
                binding.reportBanner.visibility = View.VISIBLE
                binding.reportBannerTitle.text = getString(R.string.report_prompt_title, PeriodLabels.monthInSentence(month))
            }
        }
        viewModel.screenMode.observe(viewLifecycleOwner) { applyScreenMode() }
        viewModel.transactions.observe(viewLifecycleOwner) { rows ->
            latestTransactions = rows
            renderBreakdown(PeriodBreakdown.from(
                rows,
                getString(R.string.stats_no_category),
                getString(R.string.stats_no_tag)
            ))
            applyScreenMode()
        }
        viewModel.displayedTransactions.observe(viewLifecycleOwner) { applyScreenMode() }
        viewModel.error.observe(viewLifecycleOwner) { msg ->
            msg?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    /** Balance, expense and income of the selected period. */
    private fun renderHero() {
        val range = viewModel.selectedRange.value ?: return
        val totals = viewModel.periodTotals.value ?: TypeSums.ZERO
        val wholeMonth = range.wholeMonth()
        val label = when {
            wholeMonth != null ->
                getString(R.string.hero_balance_named, PeriodLabels.monthInSentence(wholeMonth))
            range.startInclusive == range.endInclusive ->
                getString(R.string.hero_balance_named, PeriodLabels.range(range))
            else -> getString(R.string.hero_balance_period)
        }
        binding.hero.bindHero(
            HeroTotals(
                label = label,
                expense = totals.expense,
                income = totals.income
            )
        )
    }

    /** The preset that produced the range is shown as chosen; a hand-picked range leaves none chosen. */
    private fun highlightPeriodChip(range: UtcDateRange) {
        val today = LocalDate.now(ZoneOffset.UTC)
        val thisMonth = YearMonth.now(ZoneOffset.UTC)
        val active = when {
            range == UtcDateRange(today, today) -> binding.chipToday
            range == UtcDateRange(today.minusDays(6), today) -> binding.chipSevenDays
            range == thisMonth.toUtcRange() -> binding.chipMonth
            range == thisMonth.minusMonths(1).toUtcRange() -> binding.chipPrevMonth
            else -> null
        }
        // clearCheck() may drop the selection; unchecking the chosen chip one by one may not.
        binding.periodChips.clearCheck()
        active?.isChecked = true
    }

    private fun showDateRangePicker() {
        val b = MaterialDatePicker.Builder.dateRangePicker().setTitleText(getString(R.string.pick_period_title))
        viewModel.transactionDateBounds.value?.let { (minD, maxD) ->
            val startMs = minD.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val endMs = maxD.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - 1L
            if (startMs <= endMs) {
                b.setCalendarConstraints(
                    CalendarConstraints.Builder()
                        .setStart(startMs)
                        .setEnd(endMs)
                        .build()
                )
            }
        }
        val range = viewModel.selectedRange.value
            ?: UtcDateRange(LocalDate.now(ZoneOffset.UTC), LocalDate.now(ZoneOffset.UTC))
        val startMs = range.startInclusive.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMs = range.endInclusive.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        b.setSelection(androidx.core.util.Pair.create(startMs, endMs))
        val picker = b.build()
        picker.addOnPositiveButtonClickListener {
            val sel = picker.selection
            if (sel != null) {
                val start = millisToUtcDate(sel.first)
                val end = millisToUtcDate(sel.second)
                viewModel.setRange(start, end)
            }
        }
        picker.show(childFragmentManager, "tx_range")
    }

    private fun millisToUtcDate(utcMillis: Long): LocalDate {
        return Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    }

    private fun renderBreakdown(breakdown: PeriodBreakdown) {
        val expenseColor = ContextCompat.getColor(requireContext(), R.color.budget_expense_bar)
        val incomeColor = ContextCompat.getColor(requireContext(), R.color.budget_income_bar)
        bindSlices(
            binding.statsExpenseCategories,
            breakdown.expensesByCategory,
            BreakdownSection.EXPENSE_CATEGORY,
            getString(R.string.no_expenses_in_period),
            expenseColor,
            barHeightDp = 14
        )
        bindSlices(
            binding.statsIncomeCategories,
            breakdown.incomeByCategory,
            BreakdownSection.INCOME_CATEGORY,
            getString(R.string.no_income_in_period),
            incomeColor,
            barHeightDp = 10
        )
        bindSlices(
            binding.statsExpenseTags,
            breakdown.expensesByTag,
            BreakdownSection.EXPENSE_TAG,
            getString(R.string.no_expenses_in_period),
            expenseColor,
            barHeightDp = 10
        )
        bindSlices(
            binding.statsIncomeTags,
            breakdown.incomeByTag,
            BreakdownSection.INCOME_TAG,
            getString(R.string.no_income_in_period),
            incomeColor,
            barHeightDp = 10
        )
        applyOpenBreakdown()
    }

    private fun toggleBreakdown(section: BreakdownSection) {
        openBreakdown = if (openBreakdown == section) null else section
        monthsBreakdownOpen = false
        applyOpenBreakdown()
    }

    private fun toggleMonthsBreakdown() {
        monthsBreakdownOpen = !monthsBreakdownOpen
        openBreakdown = null
        applyOpenBreakdown()
    }

    private fun applyOpenBreakdown() {
        val primary = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorPrimary)
        val normal = ContextCompat.getColor(requireContext(), R.color.budget_on_background)
        fun apply(title: TextView, container: View, opened: Boolean) {
            container.visibility = if (opened) View.VISIBLE else View.GONE
            title.setTextColor(if (opened) primary else normal)
        }
        apply(
            binding.statsExpenseCategoryTitle, binding.statsExpenseCategories,
            openBreakdown == BreakdownSection.EXPENSE_CATEGORY
        )
        apply(
            binding.statsIncomeCategoryTitle, binding.statsIncomeCategories,
            openBreakdown == BreakdownSection.INCOME_CATEGORY
        )
        apply(
            binding.statsExpenseTagTitle, binding.statsExpenseTags,
            openBreakdown == BreakdownSection.EXPENSE_TAG
        )
        apply(
            binding.statsIncomeTagTitle, binding.statsIncomeTags,
            openBreakdown == BreakdownSection.INCOME_TAG
        )
        apply(binding.statsMonthsTitle, binding.statsMonths, monthsBreakdownOpen)
    }

    private fun bindSlices(
        container: LinearLayout,
        slices: List<BreakdownSlice>,
        section: BreakdownSection,
        emptyText: String,
        barColor: Int,
        barHeightDp: Int
    ) {
        container.removeAllViews()
        if (slices.isEmpty()) {
            container.addView(TextView(requireContext()).apply {
                text = emptyText
                setTextColor(ContextCompat.getColor(requireContext(), R.color.budget_text_secondary))
                textSize = 15f
                setPadding(0, 0, 0, (8 * resources.displayMetrics.density).toInt())
            })
            return
        }
        val inflater = LayoutInflater.from(container.context)
        val barHeightPx = (barHeightDp * resources.displayMetrics.density).toInt()
        for (slice in slices) {
            val row = ItemBreakdownSliceBinding.inflate(inflater, container, true)
            val amountText = getString(
                R.string.stats_amount_share,
                MoneyFormat.format(slice.amount),
                formatBreakdownShare(slice.share)
            )
            row.sliceLabel.text = slice.label
            row.sliceAmount.text = amountText
            row.root.contentDescription = "${slice.label}, $amountText"
            row.root.setOnClickListener { openSliceTransactions(section, slice) }
            row.barFill.setBackgroundColor(barColor)
            row.barTrack.layoutParams = row.barTrack.layoutParams.apply {
                height = barHeightPx
            }
            setBarShare(row.barFill, row.barRest, slice.share)
        }
    }

    private fun bindTrend(months: List<MonthSums>) {
        if (months.isEmpty()) return
        val window = months.takeLast(if (viewModel.showYear) 12 else 6)
        binding.trendTitle.text = getString(
            R.string.trend_title, PeriodLabels.month(window.first().month), PeriodLabels.month(window.last().month)
        )
        binding.monthlyChart.show(
            window.map { PeriodLabels.monthName(it.month).take(3) },
            listOf(getString(R.string.lists_tab_income), getString(R.string.lists_tab_expense)),
            listOf(window.map { it.sums.income }, window.map { it.sums.expense }), false
        )
    }

    /** One row per month; the bar is the month's expenses relative to the most expensive month shown. */
    private fun bindMonths(months: List<MonthSums>) {
        bindTrend(months)
        val container = binding.statsMonths
        container.removeAllViews()
        if (months.isEmpty()) return
        val inflater = LayoutInflater.from(container.context)
        val primary = MaterialColors.getColor(binding.root, com.google.android.material.R.attr.colorPrimary)
        val normal = ContextCompat.getColor(requireContext(), R.color.budget_on_background)
        val selectedMonth = viewModel.selectedRange.value?.wholeMonth()
        val maxExpense = months.maxOf { it.sums.expense }
        for (item in months) {
            val row = ItemMonthRowBinding.inflate(inflater, container, true)
            // The year is spelled out only where it changes, so the column is easier to scan.
            val withYear = item.month == months.first().month || item.month.monthValue == 1
            val label = if (withYear) PeriodLabels.month(item.month) else PeriodLabels.monthName(item.month)
            row.monthLabel.text = label
            row.monthLabel.setTextColor(if (item.month == selectedMonth) primary else normal)
            // An empty month is a dash, not a signed zero; income is only shown when there was any.
            val expenseText = if (item.sums.expense > 0.0) {
                getString(R.string.money_expense, MoneyFormat.format(item.sums.expense))
            } else {
                "—"
            }
            val incomeText = if (item.sums.income > 0.0) {
                getString(R.string.money_income, MoneyFormat.format(item.sums.income))
            } else {
                null
            }
            row.monthExpense.text = expenseText
            row.monthIncome.text = incomeText
            row.monthIncome.visibility = if (incomeText == null) View.GONE else View.VISIBLE
            row.root.contentDescription = listOfNotNull(label, expenseText, incomeText).joinToString(", ")
            row.root.setOnClickListener { viewModel.showMonth(item.month) }
            setBarShare(row.barFill, row.barRest, if (maxExpense > 0.0) item.sums.expense / maxExpense else 0.0)
        }
    }

    private fun openSliceTransactions(section: BreakdownSection, slice: BreakdownSlice) {
        openSlice = OpenSlice(section, slice.label)
        scrollSliceToTop = true
        viewModel.showSummary()
        applyScreenMode()
    }

    private fun closeSliceTransactions() {
        openSlice = null
        applyScreenMode()
    }

    private fun openReportPrompt() {
        val month = viewModel.reportPromptMonth.value ?: return
        viewModel.dismissReportPrompt()
        findNavController().navigate(
            R.id.navigation_month_report,
            bundleOf(MonthlyReportFragment.ARG_YEAR_MONTH to month.toString())
        )
    }

    /**
     * Matches the body of the screen to its state: an open category or tag shows its operations,
     * otherwise the list of operations or the breakdowns, depending on the selected segment.
     */
    private fun applyScreenMode() {
        val slice = openSlice
        val listShown = slice != null || viewModel.screenMode.value == ScreenMode.TRANSACTIONS
        binding.segSummary.isActivated = !listShown
        binding.segTransactions.isActivated = listShown

        if (slice != null) {
            binding.statsScroll.visibility = View.GONE
            binding.sliceTransactionsHeader.visibility = View.VISIBLE
            binding.recycler.visibility = View.VISIBLE
            val rows = transactionsForBreakdownSlice(
                latestTransactions,
                slice.section,
                slice.label,
                getString(R.string.stats_no_category),
                getString(R.string.stats_no_tag)
            )
            binding.sliceTransactionsTitle.text = getString(
                R.string.stats_slice_transactions_title,
                slice.label,
                MoneyFormat.format(rows.sumOf { it.amount })
            )
            val scrollToTop = scrollSliceToTop
            scrollSliceToTop = false
            transactionAdapter.submitList(plainTransactions(rows)) {
                if (scrollToTop && _binding != null) {
                    binding.recycler.scrollToPosition(0)
                }
            }
            showEmptyState(if (rows.isEmpty()) getString(R.string.no_transactions_period) else null)
            return
        }

        binding.sliceTransactionsHeader.visibility = View.GONE
        binding.statsScroll.visibility = if (listShown) View.GONE else View.VISIBLE
        binding.recycler.visibility = if (listShown) View.VISIBLE else View.GONE
        if (!listShown) {
            showEmptyState(null)
            return
        }
        val rows = viewModel.displayedTransactions.value.orEmpty()
        transactionAdapter.submitList(
            groupTransactionsByDay(rows, ZoneId.systemDefault(), referenceYear())
        )
        showEmptyState(if (rows.isEmpty()) getString(R.string.no_transactions_period) else null)
    }

    private fun showEmptyState(message: String?) {
        binding.emptyState.text = message
        binding.emptyState.visibility = if (message == null) View.GONE else View.VISIBLE
    }

    private fun referenceYear(): Int =
        viewModel.selectedRange.value?.endInclusive?.year ?: LocalDate.now().year

    private fun setBarShare(fill: View, rest: View, share: Double) {
        val fillWeight = share.toFloat().coerceIn(0f, 1f)
        val restWeight = (1f - fillWeight).coerceIn(0f, 1f)
        val fillParams = fill.layoutParams as LinearLayout.LayoutParams
        val restParams = rest.layoutParams as LinearLayout.LayoutParams
        fillParams.weight = if (fillWeight == 0f) 0f else fillWeight
        restParams.weight = if (restWeight == 0f) 0f else restWeight
        fill.visibility = if (fillWeight <= 0f) View.GONE else View.VISIBLE
        rest.visibility = if (restWeight <= 0f) View.GONE else View.VISIBLE
        fill.layoutParams = fillParams
        rest.layoutParams = restParams
    }

    private fun openEdit(row: TransactionDayRow) {
        findNavController().navigate(
            R.id.navigation_edit_transaction,
            AddTransactionFragment.editArgs(row.id)
        )
    }

    private fun confirmDeleteTransaction(row: TransactionDayRow) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_transaction_title)
            .setMessage(getString(R.string.delete_transaction_message, row.amount, row.category ?: "—"))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewModel.deleteTransaction(row.id)
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private data class OpenSlice(
    val section: BreakdownSection,
    val label: String
)
