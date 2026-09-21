package com.example.budget.ui.transactions

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.databinding.FragmentTransactionsBinding
import com.example.budget.ui.FinanceViewModelFactory
import com.example.budget.data.db.TransactionDayRow
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!

    private val dayFormatter = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale("ru", "RU"))

    private val viewModel: TransactionsViewModel by viewModels {
        val app = requireActivity().application as BudgetApplication
        FinanceViewModelFactory(app, app.repository)
    }

    private lateinit var transactionAdapter: TransactionAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        transactionAdapter = TransactionAdapter { row -> confirmDeleteTransaction(row) }
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = transactionAdapter

        binding.buttonPickPeriod.setOnClickListener { showDateRangePicker() }
        binding.buttonToday.setOnClickListener { viewModel.setTodayUtc() }
        binding.buttonSevenDays.setOnClickListener { viewModel.setLastSevenDaysUtc() }
        binding.buttonMonth.setOnClickListener { viewModel.setCurrentMonthUtc() }
        binding.buttonExpenseDetails.setOnClickListener { viewModel.toggleExpenseDetails() }
        binding.buttonIncomeDetails.setOnClickListener { viewModel.toggleIncomeDetails() }

        viewModel.selectedRange.observe(viewLifecycleOwner) { range ->
            binding.dayLabel.text = formatRange(range)
        }
        viewModel.periodTotals.observe(viewLifecycleOwner) { totals ->
            val locale = Locale("ru", "RU")
            fun fmt(amount: Double) = String.format(locale, "%.2f", amount)
            binding.totalsExpense.text = getString(R.string.period_totals_expense, fmt(totals.expenseSum))
            binding.totalsIncome.text = getString(R.string.period_totals_income, fmt(totals.incomeSum))
        }
        viewModel.listDetailMode.observe(viewLifecycleOwner) { mode ->
            val hidden = mode == TransactionsListDetailMode.HIDDEN
            binding.recycler.visibility = if (hidden) View.GONE else View.VISIBLE
            if (hidden) {
                binding.emptyState.visibility = View.GONE
            } else {
                updateTransactionsEmptyState(viewModel.displayedTransactions.value.orEmpty(), mode)
            }
        }
        viewModel.displayedTransactions.observe(viewLifecycleOwner) { rows ->
            transactionAdapter.submitList(rows)
            updateTransactionsEmptyState(rows, viewModel.listDetailMode.value)
        }
        viewModel.error.observe(viewLifecycleOwner) { msg ->
            msg?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun formatRange(range: UtcDateRange): String {
        val s = range.startInclusive
        val e = range.endInclusive
        if (s == e) return s.format(dayFormatter)
        return "${s.format(dayFormatter)} — ${e.format(dayFormatter)}"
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

    private fun updateTransactionsEmptyState(
        rows: List<TransactionDayRow>,
        mode: TransactionsListDetailMode?
    ) {
        if (mode == null || mode == TransactionsListDetailMode.HIDDEN) {
            binding.emptyState.visibility = View.GONE
            return
        }
        if (rows.isEmpty()) {
            binding.emptyState.visibility = View.VISIBLE
            binding.emptyState.text = when (mode) {
                TransactionsListDetailMode.EXPENSE -> getString(R.string.no_expenses_in_period)
                TransactionsListDetailMode.INCOME -> getString(R.string.no_income_in_period)
                TransactionsListDetailMode.HIDDEN -> getString(R.string.no_transactions_period)
            }
        } else {
            binding.emptyState.visibility = View.GONE
        }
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
