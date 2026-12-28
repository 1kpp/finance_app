package com.example.budget.ui.transactions

import android.app.Application
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.stats.MonthSums
import com.example.budget.data.stats.SpendingPace
import com.example.budget.data.stats.pace
import com.example.budget.data.stats.sumByMonth
import com.example.budget.data.stats.TypeSums
import com.example.budget.data.stats.typeSums
import com.example.budget.ui.report.ReportPromptStore
import com.example.budget.ui.report.reportPromptMonth
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/** What the body of the screen shows: the breakdowns or the list of operations. */
enum class ScreenMode {
    SUMMARY,
    TRANSACTIONS
}

class TransactionsViewModel(
    private val repository: FinanceRepository,
    application: Application
) : ViewModel() {

    private val _selectedRange = MutableLiveData(UtcDateRange(todayUtc(), todayUtc()))
    val selectedRange: LiveData<UtcDateRange> = _selectedRange

    private val _transactions = MutableLiveData<List<TransactionDayRow>>(emptyList())
    val transactions: LiveData<List<TransactionDayRow>> = _transactions

    private val _screenMode = MutableLiveData(ScreenMode.SUMMARY)
    val screenMode: LiveData<ScreenMode> = _screenMode

    private val _displayedTransactions = MediatorLiveData<List<TransactionDayRow>>()
    val displayedTransactions: LiveData<List<TransactionDayRow>> = _displayedTransactions

    private val _periodTotals = MutableLiveData(TypeSums.ZERO)
    val periodTotals: LiveData<TypeSums> = _periodTotals

    /** Whether [stepForward] still leads to a period that has begun. */
    private val _canStepForward = MutableLiveData(true)
    val canStepForward: LiveData<Boolean> = _canStepForward

    private val _pace = MutableLiveData<SpendingPace>()
    val spendingPace: LiveData<SpendingPace> = _pace
    var showYear = false

    private val _monthDynamics = MutableLiveData<List<MonthSums>>(emptyList())
    val monthDynamics: LiveData<List<MonthSums>> = _monthDynamics

    /** Finished month whose report is offered on top of the screen, or null when there is nothing to offer. */
    private val _reportPromptMonth = MutableLiveData<YearMonth?>(null)
    val reportPromptMonth: LiveData<YearMonth?> = _reportPromptMonth

    private val _transactionDateBounds = MutableLiveData<Pair<LocalDate, LocalDate>?>(null)
    val transactionDateBounds: LiveData<Pair<LocalDate, LocalDate>?> = _transactionDateBounds

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    private val reportPromptStore = ReportPromptStore(application)

    init {
        val recomputeDisplayed = {
            val rows = _transactions.value ?: emptyList()
            _displayedTransactions.value = when (_screenMode.value ?: ScreenMode.SUMMARY) {
                ScreenMode.SUMMARY -> emptyList()
                ScreenMode.TRANSACTIONS -> rows
            }
        }
        _displayedTransactions.addSource(_transactions) { recomputeDisplayed() }
        _displayedTransactions.addSource(_screenMode) { recomputeDisplayed() }
        recomputeDisplayed()
    }

    fun showSummary() {
        if (_screenMode.value != ScreenMode.SUMMARY) {
            _screenMode.value = ScreenMode.SUMMARY
        }
    }

    fun showTransactions() {
        if (_screenMode.value != ScreenMode.TRANSACTIONS) {
            _screenMode.value = ScreenMode.TRANSACTIONS
        }
    }

    fun setRange(start: LocalDate, end: LocalDate) {
        val s = minOf(start, end)
        val e = maxOf(start, end)
        _selectedRange.value = UtcDateRange(s, e)
        _screenMode.value = ScreenMode.SUMMARY
        refresh()
    }

    fun setTodayUtc() {
        val t = todayUtc()
        setRange(t, t)
    }

    /** Last 7 UTC calendar days ending today (inclusive). */
    fun setLastSevenDaysUtc() {
        val end = todayUtc()
        val start = end.minusDays(6)
        setRange(start, end)
    }

    /** Current UTC month, first through last day. */
    fun setCurrentMonthUtc() = showMonth(YearMonth.now(ZoneOffset.UTC))

    /** The month before the current one. */
    fun setPreviousMonthUtc() = showMonth(YearMonth.now(ZoneOffset.UTC).minusMonths(1))

    fun showMonth(month: YearMonth) = moveTo(month.toUtcRange())

    /** One period back: a month for whole months, the same number of days otherwise. */
    fun stepBack() = moveTo(currentRange().shifted(-1))

    fun stepForward() = moveTo(currentRange().shifted(1))

    fun dismissReportPrompt() {
        _reportPromptMonth.value?.let(reportPromptStore::markSeen)
        _reportPromptMonth.value = null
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
                val range = currentRange()
                val rows = repository.transactionsForDateRangeInclusive(range.startInclusive, range.endInclusive)
                val endMonth = YearMonth.from(range.endInclusive)
                val first = endMonth.minusMonths(DYNAMICS_MONTHS - 1L)
                val amounts = repository.amountsBetween(first.atDay(1), endMonth.atEndOfMonth())
                val monthSums = amounts.sumByMonth(first, endMonth, ZoneOffset.UTC)
                val pace = amounts.pace(endMonth, todayUtc(), ZoneOffset.UTC)
                // The range may have changed while the queries were running; their results are stale then.
                if (currentRange() != range) return@launch

                _transactions.value = rows
                _periodTotals.value = rows.typeSums()
                _canStepForward.value = range.canStepForward(todayUtc())
                _monthDynamics.value = monthSums
                _pace.value = pace
                _reportPromptMonth.value =
                    reportPromptMonth(YearMonth.now(ZoneOffset.UTC), monthSums, reportPromptStore.seenMonth)
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    private fun moveTo(range: UtcDateRange) = setRange(range.startInclusive, range.endInclusive)

    private fun currentRange(): UtcDateRange = _selectedRange.value ?: UtcDateRange(todayUtc(), todayUtc())

    private fun todayUtc(): LocalDate = LocalDate.now(ZoneOffset.UTC)

    private companion object {
        /** Months in the "by months" breakdown, the selected one included. */
        const val DYNAMICS_MONTHS = 12
    }
}
