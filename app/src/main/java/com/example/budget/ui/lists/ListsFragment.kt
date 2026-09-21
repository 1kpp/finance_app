package com.example.budget.ui.lists

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.budget.BudgetApplication
import com.example.budget.R
import com.example.budget.databinding.FragmentListsBinding
import com.example.budget.ui.FinanceViewModelFactory
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout

class ListsFragment : Fragment() {

    private var _binding: FragmentListsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ListsViewModel by viewModels {
        val app = requireActivity().application as BudgetApplication
        FinanceViewModelFactory(app, app.repository)
    }

    private val adapter = ListRowsAdapter { row ->
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.lists_delete_confirm_title)
            .setMessage(getString(R.string.lists_delete_confirm_message, row.title))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> viewModel.deleteRow(row) }
            .show()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentListsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter

        binding.tabs.addTab(binding.tabs.newTab().setText(getString(R.string.lists_tab_tags)))
        binding.tabs.addTab(binding.tabs.newTab().setText(getString(R.string.lists_tab_expense)))
        binding.tabs.addTab(binding.tabs.newTab().setText(getString(R.string.lists_tab_income)))

        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> viewModel.setTab(ListsTab.TAGS)
                    1 -> viewModel.setTab(ListsTab.EXPENSE)
                    2 -> viewModel.setTab(ListsTab.INCOME)
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) = Unit
        })

        val tabIndex = when (viewModel.tab.value ?: ListsTab.TAGS) {
            ListsTab.TAGS -> 0
            ListsTab.EXPENSE -> 1
            ListsTab.INCOME -> 2
        }
        binding.tabs.selectTab(binding.tabs.getTabAt(tabIndex), true)

        binding.buttonAdd.setOnClickListener { showAddDialog() }

        viewModel.rows.observe(viewLifecycleOwner) { adapter.submitList(it) }
        viewModel.error.observe(viewLifecycleOwner) { msg ->
            msg?.let { Snackbar.make(binding.root, it, Snackbar.LENGTH_LONG).show() }
        }
        viewModel.info.observe(viewLifecycleOwner) { msg ->
            msg?.let {
                Snackbar.make(binding.root, it, Snackbar.LENGTH_SHORT).show()
                viewModel.consumeInfo()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun showAddDialog() {
        val input = android.widget.EditText(requireContext()).apply {
            hint = getString(R.string.name_hint)
        }
        val container = android.widget.FrameLayout(requireContext()).apply {
            val pad = (40 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        val titleRes = when (viewModel.tab.value ?: ListsTab.TAGS) {
            ListsTab.TAGS -> R.string.lists_add_dialog_title_tag
            ListsTab.EXPENSE -> R.string.lists_add_dialog_title_expense
            ListsTab.INCOME -> R.string.lists_add_dialog_title_income
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(titleRes)
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.add) { _, _ ->
                viewModel.addCurrentTabItem(input.text?.toString().orEmpty())
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
