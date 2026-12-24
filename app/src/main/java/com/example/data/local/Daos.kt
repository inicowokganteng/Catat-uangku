package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type ASC, isActive DESC, isDefault DESC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, isDefault DESC, name ASC")
    suspend fun getAllSnapshot(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL ORDER BY dateMillis DESC, createdAt DESC, id DESC")
    fun observeAllActive(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL AND periodKey = :periodKey ORDER BY dateMillis DESC, createdAt DESC, id DESC")
    fun observeActiveByPeriod(periodKey: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, createdAt DESC")
    suspend fun getAllSnapshot(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("UPDATE transactions SET deletedAt = NULL, updatedAt = :restoredAt WHERE id = :id")
    suspend fun restore(id: String, restoredAt: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun permanentDelete(id: String)

    @Query("DELETE FROM transactions WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()

    @Query("DELETE FROM transactions WHERE isTestData = 1")
    suspend fun deleteTestData()

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface MonthlyBalanceDao {
    @Query("SELECT * FROM monthly_balances ORDER BY period DESC")
    fun observeAll(): Flow<List<MonthlyBalanceEntity>>

    @Query("SELECT * FROM monthly_balances ORDER BY period DESC")
    suspend fun getAllSnapshot(): List<MonthlyBalanceEntity>

    @Query("SELECT * FROM monthly_balances WHERE period = :period LIMIT 1")
    suspend fun getByPeriod(period: String): MonthlyBalanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(balance: MonthlyBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(balances: List<MonthlyBalanceEntity>)

    @Query("DELETE FROM monthly_balances WHERE period = :period")
    suspend fun deleteByPeriod(period: String)

    @Query("DELETE FROM monthly_balances")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY period DESC, categoryId ASC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY period DESC")
    suspend fun getAllSnapshot(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, createdAt DESC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY createdAt DESC")
    suspend fun getAllSnapshot(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(goals: List<SavingsGoalEntity>)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts_receivables ORDER BY isSettled ASC, dueDateMillis ASC, createdAt DESC")
    fun observeAllDebts(): Flow<List<DebtReceivableEntity>>

    @Query("SELECT * FROM debt_installments ORDER BY paidDateMillis DESC")
    fun observeAllInstallments(): Flow<List<DebtInstallmentEntity>>

    @Query("SELECT * FROM debts_receivables ORDER BY createdAt DESC")
    suspend fun getAllDebtsSnapshot(): List<DebtReceivableEntity>

    @Query("SELECT * FROM debt_installments ORDER BY paidDateMillis DESC")
    suspend fun getAllInstallmentsSnapshot(): List<DebtInstallmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: DebtReceivableEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllDebts(debts: List<DebtReceivableEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallment(installment: DebtInstallmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllInstallments(installments: List<DebtInstallmentEntity>)

    @Query("DELETE FROM debt_installments WHERE debtId = :debtId")
    suspend fun deleteInstallmentsForDebt(debtId: String)

    @Query("DELETE FROM debts_receivables WHERE id = :id")
    suspend fun deleteDebtById(id: String)

    @Query("DELETE FROM debt_installments")
    suspend fun deleteAllInstallments()

    @Query("DELETE FROM debts_receivables")
    suspend fun deleteAllDebts()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_transactions ORDER BY status ASC, nextDueDateMillis ASC")
    fun observeAll(): Flow<List<RecurringTransactionEntity>>

    @Query("SELECT * FROM recurring_transactions ORDER BY nextDueDateMillis ASC")
    suspend fun getAllSnapshot(): List<RecurringTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecurringTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<RecurringTransactionEntity>)

    @Query("DELETE FROM recurring_transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recurring_transactions")
    suspend fun deleteAll()
}

@Dao
interface AuditHistoryDao {
    @Query("SELECT * FROM audit_history ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<AuditHistoryEntity>>

    @Query("SELECT * FROM audit_history ORDER BY timestamp DESC")
    suspend fun getAllSnapshot(): List<AuditHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AuditHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<AuditHistoryEntity>)

    @Query("DELETE FROM audit_history")
    suspend fun deleteAll()
}

@Dao
interface AiAuditReportDao {
    @Query("SELECT * FROM ai_audit_reports")
    fun observeAll(): Flow<List<AiAuditReportEntity>>

    @Query("SELECT * FROM ai_audit_reports ORDER BY generatedAt DESC")
    suspend fun getAllSnapshot(): List<AiAuditReportEntity>

    @Query("SELECT * FROM ai_audit_reports WHERE periodKey = :periodKey LIMIT 1")
    fun observeByPeriod(periodKey: String): Flow<AiAuditReportEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: AiAuditReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reports: List<AiAuditReportEntity>)

    @Query("DELETE FROM ai_audit_reports WHERE periodKey = :periodKey")
    suspend fun deleteByPeriod(periodKey: String)

    @Query("DELETE FROM ai_audit_reports")
    suspend fun deleteAll()
}
