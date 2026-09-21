package com.example.budget.data.db

import androidx.room.ColumnInfo

/**
 * Join projection for listing transactions with optional tag name.
 */
data class TransactionDayRow(
    val id: Long,
    @ColumnInfo(name = "user_id") val userId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long?,
    val amount: Double,
    val type: String,
    val category: String?,
    val description: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "tag_name") val tagName: String?
)
