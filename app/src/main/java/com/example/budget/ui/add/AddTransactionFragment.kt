package com.example.budget.ui.add

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.example.budget.BudgetApplication
import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.TagEntity
import com.example.budget.databinding.FragmentAddTransactionBinding
import com.example.budget.ui.FinanceViewModelFactory
import com.google.android.material.snackbar.Snackbar

class AddTransactionFragment : Fragment() {

    private var _binding: FragmentAddTransactionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: AddTransactionViewModel by viewModels {
        val app = requireActivity().application as BudgetApplication
        FinanceViewModelFactory(app, app.repository)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAddTransactionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.toggleType.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                binding.buttonExpense.id -> reloadCategorySpinner(false)
                binding.buttonIncome.id -> reloadCategorySpinner(true)
            }
        }
        binding.toggleType.check(binding.buttonExpense.id)

        binding.buttonSave.setOnClickListener { submit() }

        viewModel.expenseCategories.observe(viewLifecycleOwner) {
            if (!binding.buttonIncome.isChecked) reloadCategorySpinner(false)
        }
        viewModel.incomeCategories.observe(viewLifecycleOwner) {
            if (binding.buttonIncome.isChecked) reloadCategorySpinner(true)
        }
        viewModel.tags.observe(viewLifecycleOwner) { tags ->
            val labels = mutableListOf("Без тега")
            labels.addAll(tags.map { it.name })
            val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels)
            binding.spinnerTag.adapter = adapter
            binding.spinnerTag.tag = tags
        }
        viewModel.error.observe(viewLifecycleOwner) { msg ->
            msg?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        }
        viewModel.saveDone.observe(viewLifecycleOwner) { done ->
            if (done) {
                Snackbar.make(binding.root, "Сохранено", Snackbar.LENGTH_SHORT).show()
                binding.inputAmount.text?.clear()
                binding.inputDescription.text?.clear()
                viewModel.consumeSaveDone()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadLists()
    }

    private fun reloadCategorySpinner(isIncome: Boolean) {
        val list = if (isIncome) {
            viewModel.incomeCategories.value.orEmpty()
        } else {
            viewModel.expenseCategories.value.orEmpty()
        }
        val names = list.map { it.name }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)
        binding.spinnerCategory.adapter = adapter
        binding.spinnerCategory.tag = list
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
        viewModel.save(isIncome, amountText, categoryName, tagId, description)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
