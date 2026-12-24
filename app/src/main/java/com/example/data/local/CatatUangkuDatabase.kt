package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        MonthlyBalanceEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        DebtReceivableEntity::class,
        DebtInstallmentEntity::class,
        RecurringTransactionEntity::class,
        AuditHistoryEntity::class,
        AiAuditReportEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CatatUangkuDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun monthlyBalanceDao(): MonthlyBalanceDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun debtDao(): DebtDao
    abstract fun recurringDao(): RecurringDao
    abstract fun auditHistoryDao(): AuditHistoryDao
    abstract fun aiAuditReportDao(): AiAuditReportDao

    companion object {
        private const val DB_NAME = "catat_uangku_ledger.db"

        fun create(context: Context): CatatUangkuDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CatatUangkuDatabase::class.java,
                DB_NAME,
            ).fallbackToDestructiveMigration(dropAllTables = false)
                .build()

        fun defaultCategories(): List<CategoryEntity> = listOf(
            // Pemasukan bawaan (PRD Section 4.2)
            CategoryEntity(
                id = "cat_inc_gaji",
                name = "Gaji",
                type = TransactionType.INCOME.name,
                iconKey = "work",
                colorKey = "green",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_inc_uang_makan",
                name = "Uang makan",
                type = TransactionType.INCOME.name,
                iconKey = "restaurant",
                colorKey = "teal",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_inc_bonus",
                name = "Bonus",
                type = TransactionType.INCOME.name,
                iconKey = "stars",
                colorKey = "blue",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_inc_tunjangan",
                name = "Tunjangan",
                type = TransactionType.INCOME.name,
                iconKey = "card_giftcard",
                colorKey = "indigo",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_inc_lainnya",
                name = "Lainnya",
                type = TransactionType.INCOME.name,
                iconKey = "more",
                colorKey = "gray",
                isDefault = true,
                isActive = true,
            ),
            // Pengeluaran bawaan (PRD Section 4.2)
            CategoryEntity(
                id = "cat_exp_tagihan",
                name = "Tagihan",
                type = TransactionType.EXPENSE.name,
                iconKey = "receipt",
                colorKey = "orange",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_exp_belanja",
                name = "Belanja",
                type = TransactionType.EXPENSE.name,
                iconKey = "shopping_bag",
                colorKey = "red",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_exp_kesehatan",
                name = "Kesehatan",
                type = TransactionType.EXPENSE.name,
                iconKey = "medical",
                colorKey = "pink",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_exp_hiburan",
                name = "Hiburan",
                type = TransactionType.EXPENSE.name,
                iconKey = "movie",
                colorKey = "purple",
                isDefault = true,
                isActive = true,
            ),
            CategoryEntity(
                id = "cat_exp_lainnya",
                name = "Lainnya",
                type = TransactionType.EXPENSE.name,
                iconKey = "more",
                colorKey = "gray",
                isDefault = true,
                isActive = true,
            ),
        )
    }
}
