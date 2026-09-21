package com.example.budget.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [UserEntity::class, TagEntity::class, CategoryEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun financeDao(): FinanceDao

    companion object {
        const val FILE_NAME = "finance.db"

        fun build(context: Context): FinanceDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                FinanceDatabase::class.java,
                FILE_NAME
            )
                // Prepackaged DB копируется только при первом создании файла на устройстве.
                .createFromAsset("database/finance.db")
                .build()
        }

        fun buildInMemory(context: Context): FinanceDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                FinanceDatabase::class.java
            ).build()
        }
    }
}
