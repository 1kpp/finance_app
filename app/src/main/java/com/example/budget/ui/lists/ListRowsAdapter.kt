package com.example.budget.ui.lists

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.budget.databinding.ItemNamedRowBinding

class ListRowsAdapter(
    private val onDelete: (NamedRow) -> Unit
) : ListAdapter<NamedRow, ListRowsAdapter.VH>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemNamedRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemNamedRowBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: NamedRow) {
            binding.title.text = row.title
            binding.buttonDelete.setOnClickListener { onDelete(row) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<NamedRow>() {
            override fun areItemsTheSame(a: NamedRow, b: NamedRow) = a.id == b.id
            override fun areContentsTheSame(a: NamedRow, b: NamedRow) = a == b
        }
    }
}
