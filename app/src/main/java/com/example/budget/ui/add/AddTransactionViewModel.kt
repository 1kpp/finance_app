package com.example.budget.ui.add

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.TagEntity
import com.example.budget.data.db.TransactionDayRow
import kotlinx.coroutines.launch

/** What the add form pre-selects and offers as chips for one transaction type. */
data class CategoryHints(val lastUsed: String?, val frequent: List<String>) {
    companion object {
        val EMPTY = CategoryHints(null, emptyList())
    }
}

class AddTransactionViewModel(
    private val repository: FinanceRepository
) : ViewModel() {

    private val _expenseCategories = MutableLiveData<List<CategoryEntity>>(emptyList())
    val expenseCategories: LiveData<List<CategoryEntity>> = _expenseCategories

    private val _incomeCategories = MutableLiveData<List<CategoryEntity>>(emptyList())
    val incomeCategories: LiveData<List<CategoryEntity>> = _incomeCategories

    private val _tags = MutableLiveData<List<TagEntity>>(emptyList())
    val tags: LiveData<List<TagEntity>> = _tags

    private val _expenseHints = MutableLiveData(CategoryHints.EMPTY)
    val expenseHints: LiveData<CategoryHints> = _expenseHints

    private val _incomeHints = MutableLiveData(CategoryHints.EMPTY)
    val incomeHints: LiveData<CategoryHints> = _incomeHints

    private val _saveDone = MutableLiveData(false)
    val saveDone: LiveData<Boolean> = _saveDone

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    private val _editing = MutableLiveData<TransactionDayRow?>(null)
    val editing: LiveData<TransactionDayRow?> = _editing

    private val _editLoadFailed = MutableLiveData(false)
    val editLoadFailed: LiveData<Boolean> = _editLoadFailed

    fun hints(isIncome: Boolean): LiveData<CategoryHints> = if (isIncome) incomeHints else expenseHints

    fun reloadLists() {
        viewModelScope.launch {
            try {
                _error.value = null
                // Hints go first: the form picks the default category once the category lists arrive.
                _expenseHints.value = loadHints(isIncome = false)
                _incomeHints.value = loadHints(isIncome = true)
                _expenseCategories.value = repository.listCategories("expense")
                _incomeCategories.value = repository.listCategories("income")
                _tags.value = repository.listTags()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    private suspend fun loadHints(isIncome: Boolean): CategoryHints {
        val type = if (isIncome) "income" else "expense"
        return CategoryHints(
            lastUsed = repository.lastUsedCategory(type),
            frequent = repository.frequentCategories(type).map { it.name }
        )
    }

    fun loadForEdit(transactionId: Long) {
        viewModelScope.launch {
            try {
                _error.value = null
                val row = repository.transactionById(transactionId)
                if (row == null) {
                    _editLoadFailed.value = true
                } else {
                    _editing.value = row
                }
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
                _editLoadFailed.value = true
            }
        }
    }

    fun save(
        isIncome: Boolean,
        amountText: String,
        categoryName: String,
        tagIdOrNull: Long?,
        description: String?,
        editingId: Long?
    ) {
        val amount = FinanceRepository.parseAmount(amountText)
        if (amount == null) {
            _error.value = "Введите сумму больше нуля"
            return
        }
        val catTrim = categoryName.trim()
        if (catTrim.isEmpty()) {
            _error.value = "Выберите категорию"
            return
        }
        val type = if (isIncome) "income" else "expense"
        viewModelScope.launch {
            try {
                _error.value = null
                val category = repository.getOrCreateCategoryForTransaction(type, catTrim)
                val descriptionText = description?.trim()?.takeIf { it.isNotEmpty() }
                if (editingId != null) {
                    val updated = repository.updateTransaction(
                        transactionId = editingId,
                        type = type,
                        amount = amount,
                        category = category,
                        description = descriptionText,
                        tagId = tagIdOrNull
                    )
                    if (!updated) {
                        _error.value = "Операция не найдена"
                        return@launch
                    }
                } else {
                    repository.addTransaction(
                        type = type,
                        amount = amount,
                        category = category,
                        description = descriptionText,
                        tagId = tagIdOrNull
                    )
                }
                _saveDone.value = true
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun consumeSaveDone() {
        _saveDone.value = false
    }
}
