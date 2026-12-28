package com.example.budget.ui.transactions

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.budget.R
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.databinding.ItemTransactionBinding
import com.example.budget.format.MoneyFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TransactionAdapter(
    private val onRowClick: (TransactionDayRow) -> Unit,
    private val onDeleteClick: (TransactionDayRow) -> Unit
) : ListAdapter<TransactionListItem, TransactionAdapter.VH>(DIFF) {

    private val locale = Locale("ru", "RU")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val dateTimeFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", locale)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemTransactionBinding.inflate(inflater, parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemTransactionBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TransactionListItem) {
            val row = item.transaction
            val ctx = binding.root.context
            val isIncome = row.type == "income"
            // The sign and color tell expenses and income apart at a glance.
            binding.txSum.text = ctx.getString(
                if (isIncome) R.string.money_income else R.string.money_expense,
                MoneyFormat.format(row.amount)
            )
            binding.txSum.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isIncome) R.color.budget_income_bar else R.color.budget_expense_bar
                )
            )

            bindOptionalText(
                binding.txDetails,
                listOfNotNull(
                    row.category?.trim()?.takeIf { it.isNotEmpty() },
                    row.tagName?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" · ")
            )
            bindOptionalText(binding.txDescription, row.description?.trim().orEmpty())

            // Days are counted in the zone whose time is shown, so a card never lands under the wrong heading.
            val moment = Instant.ofEpochMilli(row.createdAt).atZone(ZoneId.systemDefault())
            binding.txDate.text = moment.format(if (item.fullDate) dateTimeFmt else timeFmt)
            bindDayHeading(ctx, item)

            binding.txContent.setOnClickListener { onRowClick(row) }
            binding.buttonEdit.setOnClickListener { onRowClick(row) }
            binding.buttonDelete.setOnClickListener { onDeleteClick(row) }
        }

        private fun bindDayHeading(ctx: Context, item: TransactionListItem) {
            val heading = item.dayHeading
            if (heading == null) {
                binding.dayHeader.visibility = View.GONE
                return
            }
            binding.dayHeader.visibility = View.VISIBLE
            binding.dayTitle.text = heading
            binding.dayTotal.text = listOfNotNull(
                item.dayExpense.takeIf { it > 0.0 }
                    ?.let { ctx.getString(R.string.money_expense, MoneyFormat.format(it)) },
                item.dayIncome.takeIf { it > 0.0 }
                    ?.let { ctx.getString(R.string.money_income, MoneyFormat.format(it)) }
            ).joinToString("   ")
        }

        private fun bindOptionalText(view: TextView, value: String) {
            if (value.isEmpty()) {
                view.visibility = View.GONE
                view.text = ""
            } else {
                view.visibility = View.VISIBLE
                view.text = value
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TransactionListItem>() {
            override fun areItemsTheSame(a: TransactionListItem, b: TransactionListItem) =
                a.transaction.id == b.transaction.id

            override fun areContentsTheSame(a: TransactionListItem, b: TransactionListItem) = a == b
        }
    }
}
