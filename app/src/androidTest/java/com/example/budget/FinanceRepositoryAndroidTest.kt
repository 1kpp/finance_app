package com.example.budget

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.FinanceDatabase
import com.example.budget.data.db.UserEntity
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceRepositoryAndroidTest {

    private lateinit var db: FinanceDatabase
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).build()
        val dao = db.financeDao()
        runBlocking {
            dao.insertUser(UserEntity(tgId = 0L, createdAt = 1L, monthlyReportEnabled = 0))
        }
        repository = FinanceRepository(db.financeDao(), ZoneOffset.UTC)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addExpense_listsOnlyThatDay() = runBlocking {
        val day = LocalDate.of(2024, 6, 10)
        val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val otherDay = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 3600_000

        repository.addTransaction("expense", 100.50, "Продукты", "обед", null, atMillis = start + 60_000)
        repository.addTransaction("expense", 20.0, "Транспорт", null, null, atMillis = otherDay)

        val rows = repository.transactionsForLocalDay(day)
        assertEquals(1, rows.size)
        assertEquals(100.50, rows[0].amount, 0.0001)
        assertEquals("expense", rows[0].type)
        assertEquals("Продукты", rows[0].category)
        assertEquals("обед", rows[0].description)
    }

    @Test
    fun addIncome_withTag() = runBlocking {
        val day = LocalDate.of(2024, 1, 2)
        val millis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 10_000
        repository.addTag("Работа")
        val tags = repository.listTags()
        val tagId = tags.first { it.name == "Работа" }.id
        repository.addTransaction("income", 5000.0, "Зарплата", null, tagId, atMillis = millis)

        val rows = repository.transactionsForLocalDay(day)
        assertEquals(1, rows.size)
        assertEquals("income", rows[0].type)
        assertEquals("Работа", rows[0].tagName)
    }

    @Test
    fun categories_addListDelete() = runBlocking {
        repository.addCategory("expense", "Книги")
        val list = repository.listCategories("expense")
        val cat = list.first { it.name == "Книги" }
        assertTrue(repository.deleteCategory(cat.id))
        val after = repository.listCategories("expense").none { it.name == "Книги" }
        assertTrue(after)
    }

    @Test
    fun deleteTag_clearsTagOnTransactions() = runBlocking {
        val day = LocalDate.of(2024, 3, 4)
        val millis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        repository.addTag("tmp")
        val tagId = repository.listTags().first { it.name == "tmp" }.id
        repository.addTransaction("expense", 10.0, "Продукты", null, tagId, atMillis = millis)
        assertTrue(repository.deleteTag(tagId))
        val row = repository.transactionsForLocalDay(day).first()
        assertNull(row.tagName)
    }

    @Test
    fun deleteTransaction_removesFromList() = runBlocking {
        val day = LocalDate.of(2024, 8, 15)
        val millis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 30_000
        repository.addTransaction("expense", 42.0, "Тест", null, null, atMillis = millis)
        val id = repository.transactionsForLocalDay(day).first().id
        assertTrue(repository.deleteTransaction(id))
        assertTrue(repository.transactionsForLocalDay(day).isEmpty())
    }

    @Test
    fun deleteTransaction_unknownId_returnsFalse() = runBlocking {
        assertFalse(repository.deleteTransaction(9_999_999L))
    }

    @Test
    fun initializeIfNeeded_bootstrapsDefaults() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val fresh = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).build()
        try {
            val repo = FinanceRepository(fresh)
            repo.initializeIfNeeded()
            assertTrue(repo.listTags().isNotEmpty())
            assertTrue(repo.listCategories("expense").isNotEmpty())
            assertTrue(repo.listCategories("income").isNotEmpty())
        } finally {
            fresh.close()
        }
    }
}
