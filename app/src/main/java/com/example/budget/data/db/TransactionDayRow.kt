package com.example.budget.data.db

import androidx.room.ColumnInfo
import com.example.budget.data.stats.TypedAmount

/**
 * Join projection for listing transactions with optional tag name.
 */
data class TransactionDayRow(
    val id: Long,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long?,
    override val amount: Double,
    override val type: String,
    val category: String?,
    val description: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "tag_name") val tagName: String?
) : TypedAmount
