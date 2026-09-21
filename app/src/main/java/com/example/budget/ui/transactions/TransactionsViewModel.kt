package com.example.budget.ui.transactions

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.TransactionDayRow
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.launch

data class PeriodTotals(
    val expenseSum: Double,
    val incomeSum: Double
)

enum class TransactionsListDetailMode {
    HIDDEN,
    EXPENSE,
    INCOME
}

class TransactionsViewModel(
    private val repository: FinanceRepository
) : ViewModel() {

    private val _selectedRange = MutableLiveData(
        UtcDateRange(
            LocalDate.now(ZoneOffset.UTC),
            LocalDate.now(ZoneOffset.UTC)
        )
    )
    val selectedRange: LiveData<UtcDateRange> = _selectedRange

    private val _transactions = MutableLiveData<List<TransactionDayRow>>(emptyList())
    val transactions: LiveData<List<TransactionDayRow>> = _transactions

    private val _listDetailMode = MutableLiveData(TransactionsListDetailMode.HIDDEN)
    val listDetailMode: LiveData<TransactionsListDetailMode> = _listDetailMode

    private val _displayedTransactions = MediatorLiveData<List<TransactionDayRow>>()
    val displayedTransactions: LiveData<List<TransactionDayRow>> = _displayedTransactions

    private val _periodTotals = MutableLiveData(PeriodTotals(0.0, 0.0))
    val periodTotals: LiveData<PeriodTotals> = _periodTotals

    private val _transactionDateBounds = MutableLiveData<Pair<LocalDate, LocalDate>?>(null)
    val transactionDateBounds: LiveData<Pair<LocalDate, LocalDate>?> = _transactionDateBounds

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    init {
        val recomputeDisplayed = {
            val rows = _transactions.value ?: emptyList()
            _displayedTransactions.value = when (_listDetailMode.value ?: TransactionsListDetailMode.HIDDEN) {
                TransactionsListDetailMode.HIDDEN -> emptyList()
                TransactionsListDetailMode.EXPENSE -> rows.filter { it.type == "expense" }
                TransactionsListDetailMode.INCOME -> rows.filter { it.type == "income" }
            }
        }
        _displayedTransactions.addSource(_transactions) { recomputeDisplayed() }
        _displayedTransactions.addSource(_listDetailMode) { recomputeDisplayed() }
        recomputeDisplayed()
    }

    fun toggleExpenseDetails() {
        _listDetailMode.value = when (_listDetailMode.value) {
            TransactionsListDetailMode.EXPENSE -> TransactionsListDetailMode.HIDDEN
            else -> TransactionsListDetailMode.EXPENSE
        }
    }

    fun toggleIncomeDetails() {
        _listDetailMode.value = when (_listDetailMode.value) {
            TransactionsListDetailMode.INCOME -> TransactionsListDetailMode.HIDDEN
            else -> TransactionsListDetailMode.INCOME
        }
    }

    fun setRange(start: LocalDate, end: LocalDate) {
        val s = minOf(start, end)
        val e = maxOf(start, end)
        _selectedRange.value = UtcDateRange(s, e)
        _listDetailMode.value = TransactionsListDetailMode.HIDDEN
        refresh()
    }

    fun setTodayUtc() {
        val t = LocalDate.now(ZoneOffset.UTC)
        setRange(t, t)
    }

    /** Last 7 UTC calendar days ending today (inclusive). */
    fun setLastSevenDaysUtc() {
        val end = LocalDate.now(ZoneOffset.UTC)
        val start = end.minusDays(6)
        setRange(start, end)
    }

    /** Current UTC month, first through last day. */
    fun setCurrentMonthUtc() {
        val ym = YearMonth.now(ZoneOffset.UTC)
        setRange(ym.atDay(1), ym.atEndOfMonth())
    }

    fun deleteTransaction(transactionId: Long) {
        viewModelScope.launch {
            try {
                _error.value = null
                if (!repository.deleteTransaction(transactionId)) {
                    _error.value = "Операция не найдена"
                }
                refresh()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                _error.value = null
                _transactionDateBounds.value = repository.transactionLocalDateBounds()
                val range = _selectedRange.value
                    ?: UtcDateRange(
                        LocalDate.now(ZoneOffset.UTC),
                        LocalDate.now(ZoneOffset.UTC)
                    )
                val rows = repository.transactionsForDateRangeInclusive(
                    range.startInclusive,
                    range.endInclusive
                )
                _transactions.value = rows
                var expense = 0.0
                var income = 0.0
                for (r in rows) {
                    when (r.type) {
                        "expense" -> expense += r.amount
                        "income" -> income += r.amount
                    }
                }
                _periodTotals.value = PeriodTotals(expense, income)
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }
}
