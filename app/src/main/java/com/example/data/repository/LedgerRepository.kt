package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AiAuditReportEntity
import com.example.data.local.AuditHistoryEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.CatatUangkuDatabase
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtInstallmentEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.DebtType
import com.example.data.local.InputMethod
import com.example.data.local.MonthlyBalanceEntity
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringStatus
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.export.CsvCodec
import com.example.data.export.CsvDeduplicationResult
import com.example.domain.Formatters
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.UUID

class LedgerRepository(private val db: CatatUangkuDatabase) {

    val allCategories: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val allActiveTransactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAllActive()
    val trashedTransactions: Flow<List<TransactionEntity>> = db.transactionDao().observeTrash()
    val allMonthlyBalances: Flow<List<MonthlyBalanceEntity>> = db.monthlyBalanceDao().observeAll()
    val allBudgets: Flow<List<BudgetEntity>> = db.budgetDao().observeAll()
    val allSavingsGoals: Flow<List<SavingsGoalEntity>> = db.savingsGoalDao().observeAll()
    val allDebts: Flow<List<DebtReceivableEntity>> = db.debtDao().observeAllDebts()
    val allDebtInstallments: Flow<List<DebtInstallmentEntity>> = db.debtDao().observeAllInstallments()
    val allRecurring: Flow<List<RecurringTransactionEntity>> = db.recurringDao().observeAll()
    val recentAuditHistory: Flow<List<AuditHistoryEntity>> = db.auditHistoryDao().observeRecent()
    val allAiAuditReports: Flow<List<AiAuditReportEntity>> = db.aiAuditReportDao().observeAll()

    suspend fun ensureDefaultCategoriesSeeded() {
        if (db.categoryDao().count() == 0) {
            db.categoryDao().insertAll(CatatUangkuDatabase.defaultCategories())
        }
    }

    // --- Transactions ---

    suspend fun addTransaction(
        type: TransactionType,
        amount: Long,
        categoryId: String?,
        categoryNameSnapshot: String,
        dateMillis: Long,
        description: String,
        notes: String = "",
        attachmentUri: String? = null,
        inputMethod: InputMethod = InputMethod.MANUAL,
        isTestData: Boolean = false,
    ): TransactionEntity {
        require(amount > 0L) { "Nominal transaksi harus lebih besar dari nol." }
        val now = System.currentTimeMillis()
        val tx = TransactionEntity(
            id = UUID.randomUUID().toString(),
            type = type.name,
            amount = amount,
            categoryId = categoryId,
            categoryNameSnapshot = categoryNameSnapshot.ifBlank { "Lainnya" },
            dateMillis = dateMillis,
            periodKey = Formatters.periodKeyFromMillis(dateMillis),
            description = description.trim().ifBlank { categoryNameSnapshot.ifBlank { type.labelId } },
            notes = notes.trim(),
            attachmentUri = attachmentUri,
            inputMethod = inputMethod.name,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            isTestData = isTestData,
        )
        db.withTransaction {
            db.transactionDao().insert(tx)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Transaction",
                    entityId = tx.id,
                    actionType = "CREATE",
                    summaryAfter = "${type.labelId} ${Formatters.formatRupiah(amount)} • ${tx.description} (${tx.categoryNameSnapshot})",
                    source = inputMethod.name,
                ),
            )
        }
        return tx
    }

    suspend fun updateTransaction(updated: TransactionEntity) {
        require(updated.amount > 0L) { "Nominal transaksi harus lebih besar dari nol." }
        val existing = db.transactionDao().getById(updated.id)
        val now = System.currentTimeMillis()
        val clean = updated.copy(
            periodKey = Formatters.periodKeyFromMillis(updated.dateMillis),
            description = updated.description.trim().ifBlank { updated.categoryNameSnapshot },
            notes = updated.notes.trim(),
            updatedAt = now,
        )
        db.withTransaction {
            db.transactionDao().update(clean)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Transaction",
                    entityId = clean.id,
                    actionType = "UPDATE",
                    summaryBefore = existing?.let {
                        "${it.transactionType.labelId} ${Formatters.formatRupiah(it.amount)} • ${it.description}"
                    }.orEmpty(),
                    summaryAfter = "${clean.transactionType.labelId} ${Formatters.formatRupiah(clean.amount)} • ${clean.description}",
                ),
            )
        }
    }

    suspend fun softDeleteTransaction(id: String) {
        val existing = db.transactionDao().getById(id) ?: return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.transactionDao().softDelete(id, now)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Transaction",
                    entityId = id,
                    actionType = "SOFT_DELETE",
                    summaryBefore = "${existing.transactionType.labelId} ${Formatters.formatRupiah(existing.amount)} • ${existing.description}",
                    summaryAfter = "Dipindahkan ke Tempat Sampah",
                ),
            )
        }
    }

    suspend fun restoreTransaction(id: String) {
        val existing = db.transactionDao().getById(id) ?: return
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.transactionDao().restore(id, now)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Transaction",
                    entityId = id,
                    actionType = "RESTORE",
                    summaryAfter = "Dipulihkan: ${existing.description} (${Formatters.formatRupiah(existing.amount)})",
                ),
            )
        }
    }

    suspend fun permanentDeleteTransaction(id: String) {
        db.transactionDao().permanentDelete(id)
    }

    suspend fun emptyTrash() {
        db.transactionDao().emptyTrash()
    }

    suspend fun importTransactionsBatch(transactions: List<TransactionEntity>): CsvDeduplicationResult {
        if (transactions.isEmpty()) return CsvDeduplicationResult(emptyList(), 0)
        return db.withTransaction {
            val existingActive = db.transactionDao().getAllSnapshot().filter { it.deletedAt == null }
            val result = CsvCodec.filterOutDuplicates(
                incoming = transactions,
                existingActive = existingActive,
            )
            if (result.uniqueTransactions.isNotEmpty()) {
                db.transactionDao().insertAll(result.uniqueTransactions)
                val skippedNote = if (result.skippedDuplicateCount > 0) {
                    " (${result.skippedDuplicateCount} duplikat dilewati)"
                } else {
                    ""
                }
                db.auditHistoryDao().insert(
                    AuditHistoryEntity(
                        entityType = "TransactionBatch",
                        entityId = UUID.randomUUID().toString(),
                        actionType = "IMPORT_CSV",
                        summaryAfter = "Impor CSV: ${result.uniqueTransactions.size} transaksi baru ditambahkan$skippedNote",
                        source = InputMethod.CSV.name,
                    ),
                )
            }
            result
        }
    }

    // --- Categories ---

    suspend fun addCategory(name: String, type: TransactionType, iconKey: String = "category", colorKey: String = "blue") {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Nama kategori tidak boleh kosong." }
        val cat = CategoryEntity(
            name = trimmed,
            type = type.name,
            iconKey = iconKey,
            colorKey = colorKey,
            isDefault = false,
            isActive = true,
        )
        db.withTransaction {
            db.categoryDao().insert(cat)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Category",
                    entityId = cat.id,
                    actionType = "CREATE",
                    summaryAfter = "Kategori ${type.labelId}: $trimmed",
                ),
            )
        }
    }

    suspend fun updateCategory(category: CategoryEntity) {
        val existing = db.categoryDao().getById(category.id)
        val updated = category.copy(
            name = category.name.trim(),
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            // Note: Historical TransactionEntity.categoryNameSnapshot is intentionally NOT overwritten
            // per PRD Section 4.3 so past records preserve the category name at record time.
            db.categoryDao().update(updated)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Category",
                    entityId = updated.id,
                    actionType = "UPDATE",
                    summaryBefore = existing?.let { "${it.name} (${if (it.isActive) "Aktif" else "Arsip"})" }.orEmpty(),
                    summaryAfter = "${updated.name} (${if (updated.isActive) "Aktif" else "Arsip"})",
                ),
            )
        }
    }

    suspend fun setCategoryActive(category: CategoryEntity, active: Boolean) {
        updateCategory(category.copy(isActive = active))
    }

    // --- Opening Balance ---

    suspend fun setOpeningBalance(
        periodKey: String,
        amount: Long,
        source: OpeningBalanceSource,
    ) {
        val (year, month) = Formatters.parsePeriod(periodKey)
        val existing = db.monthlyBalanceDao().getByPeriod(periodKey)
        val entity = MonthlyBalanceEntity(
            period = periodKey,
            month = month,
            year = year,
            openingBalance = amount,
            openingBalanceSource = source.name,
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            db.monthlyBalanceDao().upsert(entity)
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "MonthlyBalance",
                    entityId = periodKey,
                    actionType = "OPENING_BALANCE",
                    summaryBefore = existing?.let { Formatters.formatRupiah(it.openingBalance) } ?: "Belum diatur",
                    summaryAfter = "${Formatters.formatRupiah(amount)} (${source.labelId}) • ${Formatters.formatPeriodLabel(periodKey)}",
                ),
            )
        }
    }

    // --- Budgets ---

    suspend fun saveBudget(
        periodKey: String,
        categoryId: String?,
        categoryNameSnapshot: String,
        limitAmount: Long,
        existingId: String? = null,
    ) {
        require(limitAmount > 0L) { "Nominal anggaran harus lebih besar dari nol." }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val matchedExisting = existingId ?: db.budgetDao().getAllSnapshot()
                .firstOrNull { it.period == periodKey && it.categoryId == categoryId }
                ?.id
            val budget = BudgetEntity(
                id = matchedExisting ?: UUID.randomUUID().toString(),
                period = periodKey,
                categoryId = categoryId,
                categoryNameSnapshot = categoryNameSnapshot,
                limitAmount = limitAmount,
                isActive = true,
                updatedAt = now,
            )
            db.budgetDao().upsert(budget)
        }
    }

    suspend fun deleteBudget(id: String) = db.budgetDao().deleteById(id)

    // --- Savings Goals (Isolated from consumption expenses per PRD 9.2) ---

    suspend fun saveSavingsGoal(goal: SavingsGoalEntity) {
        val isDone = goal.currentAmount >= goal.targetAmount && goal.targetAmount > 0L
        db.savingsGoalDao().upsert(
            goal.copy(
                isCompleted = isDone,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun addSavingsContribution(goal: SavingsGoalEntity, contribution: Long) {
        require(contribution > 0L) { "Nominal setoran target harus lebih besar dari nol." }
        db.withTransaction {
            val latest = db.savingsGoalDao().getAllSnapshot().firstOrNull { it.id == goal.id } ?: goal
            val newAmount = latest.currentAmount + contribution
            val isDone = newAmount >= latest.targetAmount && latest.targetAmount > 0L
            db.savingsGoalDao().upsert(
                latest.copy(
                    currentAmount = newAmount,
                    isCompleted = isDone,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "SavingsGoal",
                    entityId = latest.id,
                    actionType = "CONTRIBUTION",
                    summaryAfter = "Alokasi ke target '${latest.name}': +${Formatters.formatRupiah(contribution)} (tidak dihitung sebagai pengeluaran konsumsi)",
                ),
            )
        }
    }

    suspend fun deleteSavingsGoal(id: String) = db.savingsGoalDao().deleteById(id)

    // --- Debts & Receivables (Isolated from income/consumption per PRD 10.3) ---

    suspend fun addDebtReceivable(
        type: DebtType,
        counterpartyName: String,
        principalAmount: Long,
        recordDateMillis: Long,
        dueDateMillis: Long?,
        notes: String,
    ) {
        require(principalAmount > 0L) { "Nominal pokok harus lebih besar dari nol." }
        val entity = DebtReceivableEntity(
            type = type.name,
            counterpartyName = counterpartyName.trim(),
            principalAmount = principalAmount,
            recordDateMillis = recordDateMillis,
            dueDateMillis = dueDateMillis,
            notes = notes.trim(),
        )
        db.debtDao().upsertDebt(entity)
        db.auditHistoryDao().insert(
            AuditHistoryEntity(
                entityType = "DebtReceivable",
                entityId = entity.id,
                actionType = "CREATE",
                summaryAfter = "${type.labelId} ${entity.counterpartyName}: ${Formatters.formatRupiah(principalAmount)} (terpisah dari pemasukan/konsumsi)",
            ),
        )
    }

    suspend fun recordDebtInstallment(
        debt: DebtReceivableEntity,
        @Suppress("UNUSED_PARAMETER") existingPaidTotal: Long,
        amount: Long,
        paidDateMillis: Long,
        notes: String,
    ) {
        require(amount > 0L) { "Nominal cicilan harus lebih besar dari nol." }
        val installment = DebtInstallmentEntity(
            debtId = debt.id,
            amount = amount,
            paidDateMillis = paidDateMillis,
            notes = notes.trim(),
        )
        db.withTransaction {
            db.debtDao().insertInstallment(installment)
            val livePaidTotal = db.debtDao().getAllInstallmentsSnapshot()
                .filter { it.debtId == debt.id }
                .sumOf { it.amount }
            val latestDebt = db.debtDao().getAllDebtsSnapshot().firstOrNull { it.id == debt.id } ?: debt
            val settled = livePaidTotal >= latestDebt.principalAmount
            db.debtDao().upsertDebt(latestDebt.copy(isSettled = settled, updatedAt = System.currentTimeMillis()))
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "DebtInstallment",
                    entityId = installment.id,
                    actionType = "PAYMENT",
                    summaryAfter = "Cicilan ${latestDebt.debtType.labelId} (${latestDebt.counterpartyName}): ${Formatters.formatRupiah(amount)}",
                ),
            )
        }
    }

    suspend fun deleteDebt(id: String) {
        db.withTransaction {
            db.debtDao().deleteInstallmentsForDebt(id)
            db.debtDao().deleteDebtById(id)
        }
    }

    // --- Recurring Transactions (Scheduled != Posted per PRD 11.2) ---

    suspend fun saveRecurring(item: RecurringTransactionEntity) {
        require(item.amount > 0L) { "Nominal transaksi berulang harus lebih besar dari nol." }
        db.recurringDao().upsert(item.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun confirmRecurringOccurrence(item: RecurringTransactionEntity) {
        val occurrenceDate = item.nextDueDateMillis
        val nextDue = advanceRecurringDate(occurrenceDate, item.recurringFrequency)
        val shouldPause = item.endDateMillis != null && nextDue > item.endDateMillis
        db.withTransaction {
            addTransaction(
                type = item.transactionType,
                amount = item.amount,
                categoryId = item.categoryId,
                categoryNameSnapshot = item.categoryNameSnapshot,
                dateMillis = occurrenceDate,
                description = item.description,
                notes = item.notes,
                inputMethod = InputMethod.RECURRING,
            )
            db.recurringDao().upsert(
                item.copy(
                    nextDueDateMillis = nextDue,
                    lastConfirmedDateMillis = occurrenceDate,
                    status = if (shouldPause) RecurringStatus.PAUSED.name else item.status,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun skipRecurringOccurrence(item: RecurringTransactionEntity) {
        val nextDue = advanceRecurringDate(item.nextDueDateMillis, item.recurringFrequency)
        db.recurringDao().upsert(
            item.copy(
                nextDueDateMillis = nextDue,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteRecurring(id: String) = db.recurringDao().deleteById(id)

    private fun advanceRecurringDate(currentMillis: Long, freq: RecurringFrequency): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        when (freq) {
            RecurringFrequency.DAILY -> cal.add(Calendar.DAY_OF_MONTH, 1)
            RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
        }
        return cal.timeInMillis
    }

    // --- AI Audit Report persistence ---

    suspend fun saveAiAuditReport(report: AiAuditReportEntity) {
        db.aiAuditReportDao().upsert(report)
    }

    suspend fun deleteAiAuditReport(periodKey: String) {
        db.aiAuditReportDao().deleteByPeriod(periodKey)
    }

    // --- Isolated PRD Section 5.5 Test Scenario Utility (PRD 23.2 #7) ---

    suspend fun loadPrdSection55TestScenario(periodKey: String) {
        val (year, month) = Formatters.parsePeriod(periodKey)
        ensureDefaultCategoriesSeeded()
        db.withTransaction {
            db.transactionDao().deleteTestData()
            setOpeningBalance(periodKey, 1_000_000L, OpeningBalanceSource.MANUAL)
            addTransaction(
                type = TransactionType.INCOME,
                amount = 3_000_000L,
                categoryId = "cat_inc_gaji",
                categoryNameSnapshot = "Gaji",
                dateMillis = Formatters.dayStartMillis(year, month, 1),
                description = "[Uji PRD] Gaji Bulanan",
                isTestData = true,
            )
            addTransaction(
                type = TransactionType.INCOME,
                amount = 500_000L,
                categoryId = "cat_inc_uang_makan",
                categoryNameSnapshot = "Uang makan",
                dateMillis = Formatters.dayStartMillis(year, month, 3),
                description = "[Uji PRD] Uang Makan",
                isTestData = true,
            )
            addTransaction(
                type = TransactionType.EXPENSE,
                amount = 300_000L,
                categoryId = "cat_exp_tagihan",
                categoryNameSnapshot = "Tagihan",
                dateMillis = Formatters.dayStartMillis(year, month, 5),
                description = "[Uji PRD] Tagihan Listrik & Internet",
                isTestData = true,
            )
            addTransaction(
                type = TransactionType.EXPENSE,
                amount = 400_000L,
                categoryId = "cat_exp_belanja",
                categoryNameSnapshot = "Belanja",
                dateMillis = Formatters.dayStartMillis(year, month, 8),
                description = "[Uji PRD] Belanja Bulanan",
                isTestData = true,
            )
            addTransaction(
                type = TransactionType.EXPENSE,
                amount = 100_000L,
                categoryId = "cat_exp_kesehatan",
                categoryNameSnapshot = "Kesehatan",
                dateMillis = Formatters.dayStartMillis(year, month, 10),
                description = "[Uji PRD] Obat & Vitamin",
                isTestData = true,
            )
        }
    }

    suspend fun clearTestData() {
        db.withTransaction {
            db.transactionDao().deleteTestData()
            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "TestData",
                    entityId = "prd_5_5",
                    actionType = "CLEAR_TEST_DATA",
                    summaryAfter = "Seluruh transaksi data uji PRD 5.5 dibersihkan",
                ),
            )
        }
    }

    // --- Full Backup & Restore Snapshots ---

    suspend fun exportFullSnapshot(): FullDatabaseSnapshot = FullDatabaseSnapshot(
        categories = db.categoryDao().getAllSnapshot(),
        transactions = db.transactionDao().getAllSnapshot(),
        monthlyBalances = db.monthlyBalanceDao().getAllSnapshot(),
        budgets = db.budgetDao().getAllSnapshot(),
        savingsGoals = db.savingsGoalDao().getAllSnapshot(),
        debts = db.debtDao().getAllDebtsSnapshot(),
        debtInstallments = db.debtDao().getAllInstallmentsSnapshot(),
        recurring = db.recurringDao().getAllSnapshot(),
        aiAuditReports = db.aiAuditReportDao().getAllSnapshot(),
    )

    suspend fun restoreFullSnapshot(snapshot: FullDatabaseSnapshot, replaceExisting: Boolean) {
        db.withTransaction {
            if (replaceExisting) {
                db.transactionDao().deleteAll()
                db.categoryDao().deleteAll()
                db.monthlyBalanceDao().deleteAll()
                db.budgetDao().deleteAll()
                db.savingsGoalDao().deleteAll()
                db.debtDao().deleteAllInstallments()
                db.debtDao().deleteAllDebts()
                db.recurringDao().deleteAll()
                db.aiAuditReportDao().deleteAll()
            }
            if (snapshot.categories.isNotEmpty()) db.categoryDao().insertAll(snapshot.categories)
            if (snapshot.transactions.isNotEmpty()) db.transactionDao().insertAll(snapshot.transactions)
            if (snapshot.monthlyBalances.isNotEmpty()) db.monthlyBalanceDao().upsertAll(snapshot.monthlyBalances)
            if (snapshot.budgets.isNotEmpty()) db.budgetDao().upsertAll(snapshot.budgets)
            if (snapshot.savingsGoals.isNotEmpty()) db.savingsGoalDao().upsertAll(snapshot.savingsGoals)
            if (snapshot.debts.isNotEmpty()) db.debtDao().upsertAllDebts(snapshot.debts)
            if (snapshot.debtInstallments.isNotEmpty()) db.debtDao().insertAllInstallments(snapshot.debtInstallments)
            if (snapshot.recurring.isNotEmpty()) db.recurringDao().upsertAll(snapshot.recurring)
            if (snapshot.aiAuditReports.isNotEmpty()) db.aiAuditReportDao().upsertAll(snapshot.aiAuditReports)

            db.auditHistoryDao().insert(
                AuditHistoryEntity(
                    entityType = "Backup",
                    entityId = UUID.randomUUID().toString(),
                    actionType = "RESTORE_BACKUP",
                    summaryAfter = if (replaceExisting) {
                        "Restore penuh (ganti data): ${snapshot.transactions.size} transaksi"
                    } else {
                        "Restore gabung: ${snapshot.transactions.size} transaksi"
                    },
                ),
            )
        }
        ensureDefaultCategoriesSeeded()
    }
}

data class FullDatabaseSnapshot(
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val monthlyBalances: List<MonthlyBalanceEntity>,
    val budgets: List<BudgetEntity>,
    val savingsGoals: List<SavingsGoalEntity>,
    val debts: List<DebtReceivableEntity>,
    val debtInstallments: List<DebtInstallmentEntity>,
    val recurring: List<RecurringTransactionEntity>,
    val aiAuditReports: List<AiAuditReportEntity> = emptyList(),
)
