package com.example.budget.ui.lists

import android.app.Application
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.budget.R
import com.example.budget.data.FinanceRepository
import kotlinx.coroutines.launch

enum class ListsTab { TAGS, EXPENSE, INCOME }

data class NamedRow(val id: Long, val title: String)

class ListsViewModel(
    private val repository: FinanceRepository,
    private val application: Application
) : ViewModel() {

    private val _tab = MutableLiveData(ListsTab.TAGS)
    val tab: LiveData<ListsTab> = _tab

    private val _rows = MutableLiveData<List<NamedRow>>(emptyList())
    val rows: LiveData<List<NamedRow>> = _rows

    private val _error = MutableLiveData<String?>(null)
    val error: LiveData<String?> = _error

    private val _info = MutableLiveData<String?>(null)
    val info: LiveData<String?> = _info

    init {
        refresh()
    }

    fun setTab(tab: ListsTab) {
        _tab.value = tab
        refresh()
    }

    fun refresh() {
        val t = _tab.value ?: ListsTab.TAGS
        viewModelScope.launch {
            try {
                _error.value = null
                _rows.value = when (t) {
                    ListsTab.TAGS -> repository.listTags().map { NamedRow(it.id, it.name) }
                    ListsTab.EXPENSE -> repository.listCategories("expense").map { NamedRow(it.id, it.name) }
                    ListsTab.INCOME -> repository.listCategories("income").map { NamedRow(it.id, it.name) }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun addCurrentTabItem(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _error.value = application.getString(R.string.lists_error_empty_name)
            return
        }
        val t = _tab.value ?: ListsTab.TAGS
        viewModelScope.launch {
            try {
                _error.value = null
                when (t) {
                    ListsTab.TAGS -> repository.addTag(trimmed)
                    ListsTab.EXPENSE -> repository.addCategory("expense", trimmed)
                    ListsTab.INCOME -> repository.addCategory("income", trimmed)
                }
                _info.value = "Добавлено"
                refresh()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun deleteRow(row: NamedRow) {
        val t = _tab.value ?: ListsTab.TAGS
        viewModelScope.launch {
            try {
                _error.value = null
                val ok = when (t) {
                    ListsTab.TAGS -> repository.deleteTag(row.id)
                    ListsTab.EXPENSE -> repository.deleteCategory(row.id)
                    ListsTab.INCOME -> repository.deleteCategory(row.id)
                }
                _info.value = if (ok) "Удалено" else "Не найдено"
                refresh()
            } catch (e: Exception) {
                _error.value = e.message ?: e.toString()
            }
        }
    }

    fun consumeInfo() {
        _info.value = null
    }
}
