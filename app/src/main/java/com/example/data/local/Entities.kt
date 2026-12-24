package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class TransactionType(val labelId: String) {
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran"),
}

enum class InputMethod(val labelId: String) {
    MANUAL("Manual"),
    TEXT("Smart Teks"),
    PHOTO_OCR("Foto/OCR"),
    VOICE("Suara"),
    CSV("Impor CSV"),
    RECURRING("Berulang"),
}

enum class OpeningBalanceSource(val labelId: String) {
    MANUAL("Input Manual"),
    CARRY_FORWARD("Saldo Akhir Bulan Lalu"),
}

enum class DebtType(val labelId: String) {
    DEBT("Utang"),
    RECEIVABLE("Piutang"),
}

enum class RecurringFrequency(val labelId: String) {
    DAILY("Harian"),
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
}

enum class RecurringStatus(val labelId: String) {
    ACTIVE("Aktif"),
    PAUSED("Dijeda"),
}

@Entity(
    tableName = "categories",
    indices = [Index(value = ["type", "isActive"])],
)
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String, // TransactionType.name
    val iconKey: String = "category",
    val colorKey: String = "blue",
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val transactionType: TransactionType
        get() = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE)
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["periodKey", "deletedAt"]),
        Index(value = ["dateMillis"]),
        Index(value = ["categoryId"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: String, // TransactionType.name
    val amount: Long, // Positive Rupiah integer; type determines sign
    val categoryId: String?,
    val categoryNameSnapshot: String,
    val dateMillis: Long,
    val periodKey: String, // YYYY-MM
    val description: String,
    val notes: String = "",
    val attachmentUri: String? = null,
    val inputMethod: String = InputMethod.MANUAL.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val isTestData: Boolean = false,
) {
    val transactionType: TransactionType
        get() = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE)

    val method: InputMethod
        get() = runCatching { InputMethod.valueOf(inputMethod) }.getOrDefault(InputMethod.MANUAL)
}

@Entity(tableName = "monthly_balances")
data class MonthlyBalanceEntity(
    @PrimaryKey val period: String, // YYYY-MM
    val month: Int,
    val year: Int,
    val openingBalance: Long,
    val openingBalanceSource: String = OpeningBalanceSource.MANUAL.name,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val source: OpeningBalanceSource
        get() = runCatching { OpeningBalanceSource.valueOf(openingBalanceSource) }
            .getOrDefault(OpeningBalanceSource.MANUAL)
}

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["period", "categoryId"])],
)
data class BudgetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val period: String, // YYYY-MM
    val categoryId: String? = null, // null = total monthly expense budget
    val categoryNameSnapshot: String = "Total Pengeluaran Bulanan",
    val limitAmount: Long,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val targetDateMillis: Long? = null,
    val isCompleted: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "debts_receivables")
data class DebtReceivableEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: String, // DebtType.name
    val counterpartyName: String,
    val principalAmount: Long,
    val recordDateMillis: Long,
    val dueDateMillis: Long? = null,
    val notes: String = "",
    val isSettled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val debtType: DebtType
        get() = runCatching { DebtType.valueOf(type) }.getOrDefault(DebtType.DEBT)
}

@Entity(
    tableName = "debt_installments",
    indices = [Index(value = ["debtId"])],
)
data class DebtInstallmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val debtId: String,
    val amount: Long,
    val paidDateMillis: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recurring_transactions")
data class RecurringTransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val type: String, // TransactionType.name
    val amount: Long,
    val categoryId: String?,
    val categoryNameSnapshot: String,
    val description: String,
    val notes: String = "",
    val frequency: String = RecurringFrequency.MONTHLY.name,
    val nextDueDateMillis: Long,
    val endDateMillis: Long? = null,
    val status: String = RecurringStatus.ACTIVE.name,
    val lastConfirmedDateMillis: Long? = null,
    val reminderEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val transactionType: TransactionType
        get() = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE)

    val recurringFrequency: RecurringFrequency
        get() = runCatching { RecurringFrequency.valueOf(frequency) }
            .getOrDefault(RecurringFrequency.MONTHLY)

    val recurringStatus: RecurringStatus
        get() = runCatching { RecurringStatus.valueOf(status) }
            .getOrDefault(RecurringStatus.ACTIVE)
}

@Entity(
    tableName = "audit_history",
    indices = [Index(value = ["timestamp"])],
)
data class AuditHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val entityType: String,
    val entityId: String,
    val actionType: String,
    val summaryBefore: String = "",
    val summaryAfter: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val source: String = "USER",
)

@Entity(tableName = "ai_audit_reports")
data class AiAuditReportEntity(
    @PrimaryKey val periodKey: String, // YYYY-MM
    val reportMarkdown: String,
    val modelUsed: String,
    val dataFingerprint: String,
    val generatedAt: Long = System.currentTimeMillis(),
)
