package com.example.budget.ui.add

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.TagEntity
import kotlinx.coroutines.launch

class AddTransactionViewModel(
    private val repository: FinanceRepository
) : ViewModel() {

    private val _expenseCategories = MutableLiveData<List<CategoryEntity>>(emptyList())
    val expenseCategories: LiveData<List<CategoryEntity>> = _expenseCategories

    private val _incomeCategories = MutableLiveData<List<CategoryEntity>>(emptyList())
    val incomeCategories: LiveData<List<CategoryEntity>> = _incomeCategories

    private val _tags = MutableLiveData<List<TagEntity>>(emptyList())
    val tags: LiveData<List<TagEntity>> = _tags

    private val _saveDone = MutableLiveData(false)
    val saveDone: LiveData<Boolean> = _saveDone

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    fun reloadLists() {
        viewModelScope.launch {
            try {
                _error.value = null
                _expenseCategories.value = repository.listCategories("expense")
                _incomeCategories.value = repository.listCategories("income")
                _tags.value = repository.listTags()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun save(
        isIncome: Boolean,
        amountText: String,
        categoryName: String,
        tagIdOrNull: Long?,
        description: String?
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
                repository.addTransaction(
                    type = type,
                    amount = amount,
                    category = category,
                    description = description?.trim()?.takeIf { it.isNotEmpty() },
                    tagId = tagIdOrNull
                )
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
