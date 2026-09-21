package com.example.budget

import android.app.Application
import com.example.budget.data.FinanceRepository
import com.example.budget.data.db.FinanceDatabase

class BudgetApplication : Application() {

    private val dataLock = Any()

    @Volatile
    private var databaseInstance: FinanceDatabase? = null

    @Volatile
    private var repositoryInstance: FinanceRepository? = null

    val database: FinanceDatabase
        get() = synchronized(dataLock) {
            databaseInstance ?: FinanceDatabase.build(this).also { databaseInstance = it }
        }

    val repository: FinanceRepository
        get() = synchronized(dataLock) {
            repositoryInstance ?: FinanceRepository(database).also { repositoryInstance = it }
        }

    /** Закрыть Room и сбросить ссылки перед заменой файла БД (импорт). */
    fun resetDataLayerForImport() {
        synchronized(dataLock) {
            databaseInstance?.close()
            databaseInstance = null
            repositoryInstance = null
        }
    }
}
