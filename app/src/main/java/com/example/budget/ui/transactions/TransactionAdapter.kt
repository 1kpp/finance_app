package com.example.budget.ui.transactions

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.budget.R
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.databinding.ItemTransactionBinding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class TransactionAdapter(
    private val onDeleteClick: (TransactionDayRow) -> Unit
) : ListAdapter<TransactionDayRow, TransactionAdapter.VH>(DIFF) {

    private val dateTimeFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale("ru", "RU"))

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemTransactionBinding.inflate(inflater, parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemTransactionBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: TransactionDayRow) {
            val ctx = binding.root.context
            val zone = ZoneId.systemDefault()
            val amountStr = String.format(Locale("ru", "RU"), "%.2f", row.amount)
            binding.txSum.text = ctx.getString(R.string.transaction_row_sum, amountStr)

            bindOptionalLine(binding.txCategory, R.string.transaction_row_category, row.category)
            bindOptionalLine(binding.txTag, R.string.transaction_row_tag, row.tagName)
            bindOptionalLine(binding.txDescription, R.string.transaction_row_description, row.description)

            val dateText = Instant.ofEpochMilli(row.createdAt).atZone(zone).format(dateTimeFmt)
            binding.txDate.text = ctx.getString(R.string.transaction_row_date, dateText)

            binding.buttonDelete.setOnClickListener { onDeleteClick(row) }
        }

        private fun bindOptionalLine(view: TextView, labelRes: Int, value: String?) {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) {
                view.visibility = View.GONE
                view.text = ""
            } else {
                view.visibility = View.VISIBLE
                view.text = view.context.getString(labelRes, v)
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TransactionDayRow>() {
            override fun areItemsTheSame(a: TransactionDayRow, b: TransactionDayRow) = a.id == b.id
            override fun areContentsTheSame(a: TransactionDayRow, b: TransactionDayRow) = a == b
        }
    }
}
