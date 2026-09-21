package com.example.budget.data

import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.DefaultData
import com.example.budget.data.db.FinanceDao
import com.example.budget.data.db.FinanceDatabase
import com.example.budget.data.db.TagEntity
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.db.TransactionEntity
import com.example.budget.data.db.UserEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class FinanceRepository(
    private val dao: FinanceDao,
    /**
     * Zone used for splitting transaction timestamps into calendar days.
     * UTC matches SQLAlchemy [datetime.utcnow] in the bot and MaterialDatePicker’s selection encoding.
     */
    private val calendarDayZone: ZoneId = ZoneOffset.UTC
) {

    constructor(database: FinanceDatabase) : this(database.financeDao())

    suspend fun initializeIfNeeded() {
        if (dao.countUsers() > 0L) return
        val now = System.currentTimeMillis()
        dao.insertUser(
            UserEntity(
                tgId = 0L,
                createdAt = now,
                monthlyReportEnabled = 0
            )
        )
        val userId = dao.firstUserId() ?: return
        bootstrapDefaults(userId, now)
    }

    /**
     * Leaves exactly one user: the one with the most transactions (tie → smaller [id]).
     * Other users and all their rows are removed via FK CASCADE / SET NULL.
     */
    suspend fun consolidateToSingleUser() {
        initializeIfNeeded()
        val total = dao.countUsers()
        if (total <= 1L) return
        val primary =
            dao.userIdWithMostTransactions()
                ?: dao.firstUserId()
                ?: return
        dao.deleteUsersExcept(primary)
    }

    private suspend fun bootstrapDefaults(userId: Long, now: Long) {
        val tagsCount = dao.countTags(userId)
        val categoriesCount = dao.countCategories(userId)
        if (tagsCount > 0L && categoriesCount > 0L) return

        for (name in DefaultData.tags) {
            getOrCreateTag(userId, name, now)
        }
        for (name in DefaultData.expenseCategories) {
            getOrCreateCategory(userId, "expense", name, now)
        }
        for (name in DefaultData.incomeCategories) {
            getOrCreateCategory(userId, "income", name, now)
        }
    }

    suspend fun requireUserId(): Long {
        initializeIfNeeded()
        return dao.firstUserId() ?: error("Local user not initialized")
    }

    suspend fun latestTransactionLocalDate(): LocalDate? {
        val userId = requireUserId()
        val ms = dao.maxCreatedAtForUser(userId) ?: return null
        return Instant.ofEpochMilli(ms).atZone(calendarDayZone).toLocalDate()
    }

    /** Inclusive calendar-date bounds (in [calendarDayZone]) of all transactions, or null if none. */
    suspend fun transactionLocalDateBounds(): Pair<LocalDate, LocalDate>? {
        val userId = requireUserId()
        val minMs = dao.minCreatedAtForUser(userId) ?: return null
        val maxMs = dao.maxCreatedAtForUser(userId) ?: return null
        val minDay = Instant.ofEpochMilli(minMs).atZone(calendarDayZone).toLocalDate()
        val maxDay = Instant.ofEpochMilli(maxMs).atZone(calendarDayZone).toLocalDate()
        return if (minDay <= maxDay) minDay to maxDay else maxDay to minDay
    }

    suspend fun addTransaction(
        type: String,
        amount: Double,
        category: String?,
        description: String?,
        tagId: Long?,
        atMillis: Long = System.currentTimeMillis()
    ) {
        val kind = type.trim().lowercase()
        require(kind == "income" || kind == "expense") { "type must be income or expense" }
        require(amount > 0) { "amount must be positive" }
        val userId = requireUserId()
        val tx = TransactionEntity(
            userId = userId,
            tagId = tagId,
            amount = amount,
            type = kind,
            category = category,
            description = description,
            createdAt = atMillis
        )
        dao.insertTransaction(tx)
    }

    suspend fun deleteTransaction(transactionId: Long): Boolean {
        val userId = requireUserId()
        return dao.deleteTransactionById(userId, transactionId) == 1
    }

    suspend fun transactionsForLocalDay(day: LocalDate): List<TransactionDayRow> {
        return transactionsForDateRangeInclusive(day, day)
    }

    /** Inclusive range of calendar days in [calendarDayZone] (UTC by default). */
    suspend fun transactionsForDateRangeInclusive(start: LocalDate, end: LocalDate): List<TransactionDayRow> {
        require(!start.isAfter(end)) { "start must be <= end" }
        val userId = requireUserId()
        val startMs = start.atStartOfDay(calendarDayZone).toInstant().toEpochMilli()
        val endMs = end.plusDays(1).atStartOfDay(calendarDayZone).toInstant().toEpochMilli()
        return dao.transactionsBetween(userId, startMs, endMs)
    }

    suspend fun listCategories(kind: String): List<CategoryEntity> {
        val userId = requireUserId()
        val k = kind.trim().lowercase()
        require(k == "income" || k == "expense") { "kind must be income or expense" }
        return dao.categoriesForUser(userId, k)
    }

    suspend fun listTags(): List<TagEntity> {
        val userId = requireUserId()
        return dao.tagsForUser(userId)
    }

    suspend fun addCategory(kind: String, name: String) {
        val userId = requireUserId()
        val now = System.currentTimeMillis()
        getOrCreateCategory(userId, kind.trim().lowercase(), name.trim(), now)
    }

    suspend fun addTag(name: String) {
        val userId = requireUserId()
        getOrCreateTag(userId, name.trim(), System.currentTimeMillis())
    }

    suspend fun deleteCategory(categoryId: Long): Boolean {
        val userId = requireUserId()
        return dao.deleteCategoryById(userId, categoryId) == 1
    }

    suspend fun deleteTag(tagId: Long): Boolean {
        val userId = requireUserId()
        dao.clearTagOnTransactions(userId, tagId)
        return dao.deleteTagById(userId, tagId) == 1
    }

    suspend fun getOrCreateCategoryForTransaction(kind: String, name: String): String {
        val userId = requireUserId()
        val now = System.currentTimeMillis()
        val k = kind.trim().lowercase()
        require(k == "income" || k == "expense") { "kind must be income or expense" }
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Category name is empty" }
        getOrCreateCategory(userId, k, trimmed, now)
        return trimmed
    }

    suspend fun getOrCreateTagForTransaction(name: String): Long {
        val userId = requireUserId()
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Tag name is empty" }
        return getOrCreateTag(userId, trimmed, System.currentTimeMillis())
    }

    private suspend fun getOrCreateTag(userId: Long, name: String, now: Long): Long {
        val existing = dao.tagByName(userId, name)
        if (existing != null) return existing.id
        return dao.insertTag(TagEntity(name = name, userId = userId, createdAt = now))
    }

    private suspend fun getOrCreateCategory(userId: Long, kind: String, name: String, now: Long): Long {
        val k = kind.trim().lowercase()
        require(k == "income" || k == "expense") { "Category kind must be income or expense" }
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Category name is empty" }
        val existing = dao.categoryByName(userId, k, trimmed)
        if (existing != null) return existing.id
        return dao.insertCategory(
            CategoryEntity(userId = userId, kind = k, name = trimmed, createdAt = now)
        )
    }

    companion object {
        fun parseAmount(text: String): Double? {
            return try {
                val cleaned = text.replace(" ", "").replace(",", ".")
                val v = cleaned.toDouble()
                if (v <= 0) null else v
            } catch (_: Exception) {
                null
            }
        }

        fun localDateFromMillis(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
            return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
        }
    }
}
