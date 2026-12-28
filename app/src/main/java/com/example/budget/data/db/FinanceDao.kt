package com.example.budget.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FinanceDao {

    @Insert
    suspend fun insertUser(user: UserEntity): Long

    @Query("SELECT COUNT(*) FROM users")
    suspend fun countUsers(): Long

    @Query("SELECT id FROM users ORDER BY id ASC LIMIT 1")
    suspend fun firstUserId(): Long?

    @Query(
        """
        SELECT user_id FROM transactions
        GROUP BY user_id
        ORDER BY COUNT(*) DESC, user_id ASC
        LIMIT 1
        """
    )
    suspend fun userIdWithMostTransactions(): Long?

    @Query("SELECT MAX(created_at) FROM transactions WHERE user_id = :userId")
    suspend fun maxCreatedAtForUser(userId: Long): Long?

    @Query("SELECT MIN(created_at) FROM transactions WHERE user_id = :userId")
    suspend fun minCreatedAtForUser(userId: Long): Long?

    @Query("SELECT * FROM tags WHERE user_id = :userId AND name = :name LIMIT 1")
    suspend fun tagByName(userId: Long, name: String): TagEntity?

    @Insert
    suspend fun insertTag(tag: TagEntity): Long

    @Query("SELECT * FROM tags WHERE user_id = :userId ORDER BY name COLLATE NOCASE ASC")
    suspend fun tagsForUser(userId: Long): List<TagEntity>

    @Query("DELETE FROM tags WHERE id = :tagId AND user_id = :userId")
    suspend fun deleteTagById(userId: Long, tagId: Long): Int

    @Query("UPDATE transactions SET tag_id = NULL WHERE user_id = :userId AND tag_id = :tagId")
    suspend fun clearTagOnTransactions(userId: Long, tagId: Long)

    @Query("SELECT * FROM categories WHERE user_id = :userId AND kind = :kind AND name = :name LIMIT 1")
    suspend fun categoryByName(userId: Long, kind: String, name: String): CategoryEntity?

    @Insert
    suspend fun insertCategory(category: CategoryEntity): Long

    @Query(
        "SELECT * FROM categories WHERE user_id = :userId AND kind = :kind ORDER BY name COLLATE NOCASE ASC"
    )
    suspend fun categoriesForUser(userId: Long, kind: String): List<CategoryEntity>

    @Query("DELETE FROM categories WHERE id = :categoryId AND user_id = :userId")
    suspend fun deleteCategoryById(userId: Long, categoryId: Long): Int

    @Insert
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Query(
        """
        UPDATE transactions
        SET amount = :amount,
            type = :type,
            category = :category,
            description = :description,
            tag_id = :tagId
        WHERE id = :transactionId AND user_id = :userId
        """
    )
    suspend fun updateTransactionById(
        userId: Long,
        transactionId: Long,
        amount: Double,
        type: String,
        category: String?,
        description: String?,
        tagId: Long?
    ): Int

    @Query("DELETE FROM transactions WHERE id = :transactionId AND user_id = :userId")
    suspend fun deleteTransactionById(userId: Long, transactionId: Long): Int

    @Query(
        """
        SELECT t.id AS id, t.user_id AS user_id, t.tag_id AS tag_id, t.amount AS amount,
               t.type AS type, t.category AS category, t.description AS description,
               t.created_at AS created_at, tag.name AS tag_name
        FROM transactions t
        LEFT JOIN tags tag ON t.tag_id = tag.id
        WHERE t.user_id = :userId AND t.id = :transactionId
        LIMIT 1
        """
    )
    suspend fun transactionById(userId: Long, transactionId: Long): TransactionDayRow?

    @Query(
        """
        SELECT t.id AS id, t.user_id AS user_id, t.tag_id AS tag_id, t.amount AS amount,
               t.type AS type, t.category AS category, t.description AS description,
               t.created_at AS created_at, tag.name AS tag_name
        FROM transactions t
        LEFT JOIN tags tag ON t.tag_id = tag.id
        WHERE t.user_id = :userId
          AND t.created_at >= :startMillis
          AND t.created_at < :endExclusiveMillis
        ORDER BY t.created_at DESC, t.id DESC
        """
    )
    suspend fun transactionsBetween(
        userId: Long,
        startMillis: Long,
        endExclusiveMillis: Long
    ): List<TransactionDayRow>

    @Query(
        """
        SELECT created_at, type, amount
        FROM transactions
        WHERE user_id = :userId AND created_at >= :startMillis AND created_at < :endExclusiveMillis
        """
    )
    suspend fun amountsBetween(
        userId: Long,
        startMillis: Long,
        endExclusiveMillis: Long
    ): List<TransactionAmountRow>

    @Query(
        """
        SELECT category FROM transactions
        WHERE user_id = :userId AND type = :type AND category IS NOT NULL AND trim(category) <> ''
        ORDER BY created_at DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun lastCategoryByType(userId: Long, type: String): String?

    @Query(
        """
        SELECT category AS name, COUNT(*) AS uses
        FROM transactions
        WHERE user_id = :userId AND type = :type AND category IS NOT NULL AND trim(category) <> ''
          AND created_at >= :sinceMillis
        GROUP BY category
        ORDER BY uses DESC, name COLLATE NOCASE ASC
        LIMIT :limit
        """
    )
    suspend fun frequentCategories(
        userId: Long,
        type: String,
        sinceMillis: Long,
        limit: Int
    ): List<CategoryUsageRow>

    @Query("SELECT COUNT(*) FROM tags WHERE user_id = :userId")
    suspend fun countTags(userId: Long): Long

    @Query("SELECT COUNT(*) FROM categories WHERE user_id = :userId")
    suspend fun countCategories(userId: Long): Long

    @Query("DELETE FROM users WHERE id != :keepUserId")
    suspend fun deleteUsersExcept(keepUserId: Long): Int
}
