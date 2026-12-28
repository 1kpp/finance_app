package com.example.budget.data.db

import androidx.room.ColumnInfo
import com.example.budget.data.stats.TypedAmount

/**
 * Lightweight projection for sums and monthly statistics: no join with tags, no text fields.
 */
data class TransactionAmountRow(
    @ColumnInfo(name = "created_at") val createdAt: Long,
    override val type: String,
    override val amount: Double
) : TypedAmount
