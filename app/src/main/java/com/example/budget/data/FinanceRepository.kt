package com.example.budget.data

import com.example.budget.data.db.CategoryEntity
import com.example.budget.data.db.CategoryUsageRow
import com.example.budget.data.db.DefaultData
import com.example.budget.data.db.FinanceDao
import com.example.budget.data.db.FinanceDatabase
import com.example.budget.data.db.TagEntity
import com.example.budget.data.db.TransactionAmountRow
import com.example.budget.data.db.TransactionDayRow
import com.example.budget.data.db.TransactionEntity
import com.example.budget.data.db.UserEntity
import com.example.budget.data.stats.MonthReport
import com.example.budget.data.stats.MonthReportBuilder
import com.example.budget.data.stats.MonthSums
import com.example.budget.data.stats.sumByMonth
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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

    suspend fun transactionById(transactionId: Long): TransactionDayRow? {
        val userId = requireUserId()
        return dao.transactionById(userId, transactionId)
    }

    suspend fun updateTransaction(
        transactionId: Long,
        type: String,
        amount: Double,
        category: String?,
        description: String?,
        tagId: Long?
    ): Boolean {
        val kind = type.trim().lowercase()
        require(kind == "income" || kind == "expense") { "type must be income or expense" }
        require(amount > 0) { "amount must be positive" }
        val userId = requireUserId()
        return dao.updateTransactionById(
            userId = userId,
            transactionId = transactionId,
            amount = amount,
            type = kind,
            category = category,
            description = description,
            tagId = tagId
        ) == 1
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
        return dao.transactionsBetween(userId, startMillis(start), endExclusiveMillis(end))
    }

    /** Amounts of an inclusive range of calendar days, without the tags join: for sums. */
    suspend fun amountsBetween(start: LocalDate, end: LocalDate): List<TransactionAmountRow> {
        require(!start.isAfter(end)) { "start must be <= end" }
        val userId = requireUserId()
        return dao.amountsBetween(userId, startMillis(start), endExclusiveMillis(end))
    }

    /** Sums for every month from [firstMonth] to [lastMonth], oldest first; months without operations are zero. */
    suspend fun monthlySums(firstMonth: YearMonth, lastMonth: YearMonth): List<MonthSums> =
        amountsBetween(firstMonth.atDay(1), lastMonth.atEndOfMonth())
            .sumByMonth(firstMonth, lastMonth, calendarDayZone)

    /** Category of the most recent transaction of this type, or null when there is none. */
    suspend fun lastUsedCategory(type: String): String? {
        val userId = requireUserId()
        return dao.lastCategoryByType(userId, requireType(type))
    }

    /** Most used categories of this type since [since], most used first. */
    suspend fun frequentCategories(
        type: String,
        since: LocalDate = LocalDate.now(calendarDayZone).minusMonths(FREQUENT_CATEGORY_MONTHS),
        limit: Int = FREQUENT_CATEGORY_LIMIT
    ): List<CategoryUsageRow> {
        val userId = requireUserId()
        return dao.frequentCategories(userId, requireType(type), startMillis(since), limit)
    }

    /** The month and the one before it, folded into a report; the previous month only feeds the deltas. */
    suspend fun monthlyReport(month: YearMonth, noCategoryLabel: String): MonthReport {
        val previous = month.minusMonths(1)
        return MonthReportBuilder.build(
            month = month,
            rows = transactionsForDateRangeInclusive(month.atDay(1), month.atEndOfMonth()),
            previousRows = transactionsForDateRangeInclusive(previous.atDay(1), previous.atEndOfMonth()),
            noCategoryLabel = noCategoryLabel
        )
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

    private fun requireType(type: String): String {
        val kind = type.trim().lowercase()
        require(kind == "income" || kind == "expense") { "type must be income or expense" }
        return kind
    }

    /** Start of the calendar day, in [calendarDayZone]. */
    private fun startMillis(day: LocalDate): Long = day.atStartOfDay(calendarDayZone).toInstant().toEpochMilli()

    private fun endExclusiveMillis(day: LocalDate): Long = startMillis(day.plusDays(1))

    companion object {
        /** How far back the frequent-category chips look, and how many of them are shown at most. */
        private const val FREQUENT_CATEGORY_MONTHS = 6L
        private const val FREQUENT_CATEGORY_LIMIT = 5

        private const val AMOUNT_NOISE = "\u00A0\u2007\u202F₽"
        private val AMOUNT_PATTERN = Regex("\\d+(\\.\\d+)?")
        private val RUBLES_SUFFIX = Regex("(?iu)руб\\.?$")

        /**
         * Positive amount from typed or pasted text. Understands any kind of space as a group
         * separator ("1 234,56"), "₽" or "руб." after the number, and either decimal separator:
         * when both "." and "," are present, the last one is the decimal one.
         */
        fun parseAmount(text: String): Double? {
            val cleaned = text
                .filterNot { it.isWhitespace() || it in AMOUNT_NOISE }
                .replace(RUBLES_SUFFIX, "")
            val dot = cleaned.lastIndexOf('.')
            val comma = cleaned.lastIndexOf(',')
            val normalized = when {
                dot < 0 && comma >= 0 -> cleaned.replace(',', '.')
                dot >= 0 && comma >= 0 ->
                    if (comma > dot) cleaned.replace(".", "").replace(',', '.') else cleaned.replace(",", "")
                else -> cleaned
            }
            if (!AMOUNT_PATTERN.matches(normalized)) return null
            val value = normalized.toDouble()
            return if (value > 0.0 && value.isFinite()) value else null
        }

        fun localDateFromMillis(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
            return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
        }
    }
}
