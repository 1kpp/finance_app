package com.example.budget.ui.add

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.TagEntity
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.databinding.FragmentAddTransactionBinding
import com.example.budget.databinding.ItemCategoryChipBinding
import com.example.budget.ui.FinanceViewModelFactory
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class AddTransactionFragment : Fragment() {

    private var _binding: FragmentAddTransactionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AddTransactionViewModel by viewModels {
        val app = requireActivity().application as BudgetApplication
        FinanceViewModelFactory(app, app.repository)
    }

    private val editingId: Long
        get() = arguments?.getLong(ARG_TRANSACTION_ID, NO_EDIT_ID) ?: NO_EDIT_ID

    private var loadedEdit: TransactionDayRow? = null
    private var editApplied = false

    /** Category selected in this form for each type; restored when the user toggles the type back. */
    private val pickedCategory = mutableMapOf<String, String>()

    private val dateTimeFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale("ru", "RU"))

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAddTransactionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toggleType.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            reloadCategorySpinner(checkedId == binding.buttonIncome.id)
        }
        if (editingId == NO_EDIT_ID) {
            binding.toggleType.check(binding.buttonExpense.id)
        }
        for (kind in listOf(KIND_EXPENSE, KIND_INCOME)) {
            savedInstanceState?.getString(STATE_PICKED_CATEGORY + kind)?.let { pickedCategory[kind] = it }
        }

        binding.buttonSave.setOnClickListener { submit() }

        binding.spinnerCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val name = parent?.getItemAtPosition(position) as? String ?: return
                pickedCategory[currentKind()] = name
                syncCategoryChips(name)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        viewModel.expenseCategories.observe(viewLifecycleOwner) {
            if (!binding.buttonIncome.isChecked) reloadCategorySpinner(false)
        }
        viewModel.incomeCategories.observe(viewLifecycleOwner) {
            if (binding.buttonIncome.isChecked) reloadCategorySpinner(true)
        }
        viewModel.expenseHints.observe(viewLifecycleOwner) {
            if (!binding.buttonIncome.isChecked) renderCategoryChips()
        }
        viewModel.incomeHints.observe(viewLifecycleOwner) {
            if (binding.buttonIncome.isChecked) renderCategoryChips()
        }
        viewModel.tags.observe(viewLifecycleOwner) { tags ->
            val previous = if (editApplied) binding.spinnerTag.selectedItem as? String else null
            val labels = mutableListOf(getString(R.string.stats_no_tag))
            labels.addAll(tags.map { it.name })
            val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels)
            binding.spinnerTag.adapter = adapter
            binding.spinnerTag.tag = tags
            val prefer = previous
                ?: loadedEdit?.tagName?.trim()?.takeIf { it.isNotEmpty() }
                ?: getString(R.string.stats_no_tag)
            val index = labels.indexOf(prefer).let { if (it < 0) 0 else it }
            binding.spinnerTag.setSelection(index)
        }
        viewModel.editing.observe(viewLifecycleOwner) { row ->
            if (row != null) showEditing(row)
        }
        viewModel.editLoadFailed.observe(viewLifecycleOwner) { failed ->
            if (failed == true) {
                Snackbar.make(binding.root, R.string.transaction_not_found, Snackbar.LENGTH_LONG).show()
                findNavController().popBackStack()
            }
        }
        viewModel.error.observe(viewLifecycleOwner) { msg ->
            msg?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        }
        viewModel.saveDone.observe(viewLifecycleOwner) { done ->
            if (done) {
                viewModel.consumeSaveDone()
                if (editingId != NO_EDIT_ID) {
                    findNavController().popBackStack()
                } else {
                    Snackbar.make(binding.root, R.string.transaction_saved, Snackbar.LENGTH_SHORT).show()
                    binding.inputAmount.text?.clear()
                    binding.inputDescription.text?.clear()
                }
            }
        }

        if (editingId != NO_EDIT_ID) {
            viewModel.loadForEdit(editingId)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadLists()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        for ((kind, name) in pickedCategory) {
            outState.putString(STATE_PICKED_CATEGORY + kind, name)
        }
    }

    private fun showEditing(row: TransactionDayRow) {
        loadedEdit = row
        val isIncome = row.type == "income"
        val typeButton = if (isIncome) binding.buttonIncome.id else binding.buttonExpense.id
        if (binding.toggleType.checkedButtonId != typeButton) {
            binding.toggleType.check(typeButton)
        } else {
            reloadCategorySpinner(isIncome)
        }
        binding.inputAmount.setText(String.format(Locale("ru", "RU"), "%.2f", row.amount))
        binding.inputDescription.setText(row.description.orEmpty())
        val dateText = Instant.ofEpochMilli(row.createdAt).atZone(ZoneId.systemDefault()).format(dateTimeFmt)
        binding.editDate.text = getString(R.string.transaction_row_date, dateText)
        binding.editDate.visibility = View.VISIBLE
        selectTag(row.tagName)
        editApplied = true
    }

    private fun reloadCategorySpinner(isIncome: Boolean) {
        val previous = if (editApplied) {
            binding.spinnerCategory.selectedItem as? String
        } else {
            pickedCategory[if (isIncome) KIND_INCOME else KIND_EXPENSE]
        }
        val list = if (isIncome) {
            viewModel.incomeCategories.value.orEmpty()
        } else {
            viewModel.expenseCategories.value.orEmpty()
        }
        val names = list.map { it.name }.toMutableList()
        val entities = list.toMutableList()
        val editName = loadedEdit
            ?.takeIf { (it.type == "income") == isIncome }
            ?.category
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (editName != null && names.none { it == editName }) {
            names.add(editName)
            entities.add(
                CategoryEntity(
                    userId = 0,
                    kind = if (isIncome) "income" else "expense",
                    name = editName,
                    createdAt = 0
                )
            )
        }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)
        binding.spinnerCategory.adapter = adapter
        binding.spinnerCategory.tag = entities
        // A new transaction starts with the category that was used last for this type.
        val lastUsed = if (editApplied) null else viewModel.hints(isIncome).value?.lastUsed
        val target = listOfNotNull(previous, editName, lastUsed).firstOrNull { it in names }
        if (target != null) {
            binding.spinnerCategory.setSelection(names.indexOf(target))
        }
        renderCategoryChips()
    }

    /** One-tap access to the most used categories of the current type, above the full list. */
    private fun renderCategoryChips() {
        // Only categories that can still be picked are offered, so a deleted one is skipped.
        val known = categoryNames().toSet()
        val frequent = viewModel.hints(binding.buttonIncome.isChecked).value?.frequent.orEmpty()
            .filter { it in known }
            .distinct()
        if (frequent.isEmpty()) {
            binding.chipsCategoryScroll.visibility = View.GONE
            return
        }
        binding.chipsCategoryScroll.visibility = View.VISIBLE
        val group = binding.chipsCategory
        group.removeAllViews()
        val inflater = LayoutInflater.from(group.context)
        val selected = binding.spinnerCategory.selectedItem as? String
        for (name in frequent) {
            val chip = ItemCategoryChipBinding.inflate(inflater, group, false).root
            chip.text = name
            chip.isChecked = name == selected
            chip.setOnClickListener { selectCategory(name) }
            group.addView(chip)
        }
    }

    private fun selectCategory(name: String) {
        val index = categoryNames().indexOf(name)
        if (index >= 0) {
            binding.spinnerCategory.setSelection(index)
        }
        syncCategoryChips(name)
    }

    private fun syncCategoryChips(selected: String?) {
        for (i in 0 until binding.chipsCategory.childCount) {
            val chip = binding.chipsCategory.getChildAt(i) as? Chip ?: continue
            chip.isChecked = chip.text == selected
        }
    }

    private fun currentKind(): String = if (binding.buttonIncome.isChecked) KIND_INCOME else KIND_EXPENSE

    private fun categoryNames(): List<String> =
        (binding.spinnerCategory.tag as? List<CategoryEntity>).orEmpty().map { it.name }

    private fun selectTag(tagName: String?) {
        val adapter = binding.spinnerTag.adapter ?: return
        val target = tagName?.trim()?.takeIf { it.isNotEmpty() } ?: getString(R.string.stats_no_tag)
        for (i in 0 until adapter.count) {
            if (adapter.getItem(i) == target) {
                binding.spinnerTag.setSelection(i)
                return
            }
        }
        binding.spinnerTag.setSelection(0)
    }

    private fun submit() {
        val isIncome = binding.buttonIncome.isChecked
        val amountText = binding.inputAmount.text?.toString().orEmpty()
        val categories = binding.spinnerCategory.tag as? List<*> ?: emptyList<Any>()
        val pos = binding.spinnerCategory.selectedItemPosition
        val categoryName = if (pos in categories.indices) {
            (categories[pos] as? CategoryEntity)?.name.orEmpty()
        } else {
            ""
        }
        val tagEntities = binding.spinnerTag.tag as? List<TagEntity> ?: emptyList()
        val tagPos = binding.spinnerTag.selectedItemPosition
        val tagId = if (tagPos <= 0) null else tagEntities.getOrNull(tagPos - 1)?.id
        val description = binding.inputDescription.text?.toString()
        viewModel.save(
            isIncome,
            amountText,
            categoryName,
            tagId,
            description,
            editingId.takeIf { it != NO_EDIT_ID }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_TRANSACTION_ID = "transactionId"
        private const val NO_EDIT_ID = -1L
        private const val KIND_EXPENSE = "expense"
        private const val KIND_INCOME = "income"
        private const val STATE_PICKED_CATEGORY = "pickedCategory:"

        fun editArgs(transactionId: Long) = bundleOf(ARG_TRANSACTION_ID to transactionId)
    }
}
