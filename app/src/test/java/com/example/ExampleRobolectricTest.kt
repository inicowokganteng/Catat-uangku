package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.export.JsonBackupManager
import com.example.data.local.CatatUangkuDatabase
import com.example.data.local.DebtType
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionType
import com.example.data.repository.LedgerRepository
import com.example.domain.Formatters
import com.example.domain.LedgerCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Keep pinned to 36; Robolectric 4.16.1 does not support API 37
class ExampleRobolectricTest {

    private lateinit var db: CatatUangkuDatabase
    private lateinit var repo: LedgerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CatatUangkuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LedgerRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appName_matchesPrdIdentity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Catat Uangku", context.getString(R.string.app_name))
    }

    @Test
    fun roomPersistence_prd55Scenario_categorySnapshot_andSecondaryIsolation() = runTest {
        val period = "2026-12"
        repo.loadPrdSection55TestScenario(period)

        // Verify PRD 5.5 initial closing balance == Rp3.700.000
        val balances = repo.allMonthlyBalances.first()
        val activeTx = repo.allActiveTransactions.first()
        val initialSummary = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = activeTx,
        )
        assertEquals(1_000_000L, initialSummary.openingBalance)
        assertEquals(3_500_000L, initialSummary.totalIncome)
        assertEquals(800_000L, initialSummary.totalExpense)
        assertEquals(3_700_000L, initialSummary.closingBalance)

        // Edit Belanja Rp400.000 -> Rp500.000 => Rp3.600.000 without duplicates
        val belanjaTx = activeTx.first { it.categoryNameSnapshot == "Belanja" }
        repo.updateTransaction(belanjaTx.copy(amount = 500_000L))

        val afterEditTx = repo.allActiveTransactions.first()
        val editedSummary = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = afterEditTx,
        )
        assertEquals(5, editedSummary.totalTransactions)
        assertEquals(900_000L, editedSummary.totalExpense)
        assertEquals(3_600_000L, editedSummary.closingBalance)

        // Category rename/deactivation MUST NOT lose historical snapshot (PRD 4.3 / AC #3)
        val belanjaCat = repo.allCategories.first().first { it.id == "cat_exp_belanja" }
        repo.updateCategory(belanjaCat.copy(name = "Belanja Harian", isActive = false))
        val txAfterCatEdit = repo.allActiveTransactions.first().first { it.id == belanjaTx.id }
        assertEquals("Belanja", txAfterCatEdit.categoryNameSnapshot)

        // Savings goal, Debt, and Unconfirmed Recurring MUST NOT alter main ledger balance (AC #14, #15, #16)
        val goal = SavingsGoalEntity(name = "Dana Darurat", targetAmount = 10_000_000L)
        repo.saveSavingsGoal(goal)
        repo.addSavingsContribution(goal, 500_000L)
        repo.addDebtReceivable(DebtType.DEBT, "Teman", 1_000_000L, System.currentTimeMillis(), null, "Pinjaman")
        val recurring = RecurringTransactionEntity(
            type = TransactionType.EXPENSE.name,
            amount = 250_000L,
            categoryId = "cat_exp_tagihan",
            categoryNameSnapshot = "Tagihan",
            description = "Internet Bulanan",
            frequency = RecurringFrequency.MONTHLY.name,
            nextDueDateMillis = Formatters.dayStartMillis(2026, 12, 20),
        )
        repo.saveRecurring(recurring)

        val txAfterSecondary = repo.allActiveTransactions.first()
        val summaryAfterSecondary = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = txAfterSecondary,
        )
        assertEquals(3_600_000L, summaryAfterSecondary.closingBalance)

        // Confirming recurring occurrence DOES post it and reduce balance by 250.000
        repo.confirmRecurringOccurrence(recurring)
        val txAfterConfirm = repo.allActiveTransactions.first()
        val summaryAfterConfirm = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = txAfterConfirm,
        )
        assertEquals(3_350_000L, summaryAfterConfirm.closingBalance)

        // Soft delete & restore test
        repo.softDeleteTransaction(belanjaTx.id)
        val summaryAfterSoftDelete = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = repo.allActiveTransactions.first(),
        )
        assertEquals(3_850_000L, summaryAfterSoftDelete.closingBalance)

        repo.restoreTransaction(belanjaTx.id)
        val summaryAfterRestore = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = balances.first { it.period == period },
            allActiveTransactions = repo.allActiveTransactions.first(),
        )
        assertEquals(3_350_000L, summaryAfterRestore.closingBalance)

        // Opening balance change on next month MUST NOT corrupt December history (PRD 5.3)
        repo.setOpeningBalance("2027-01", 2_000_000L, OpeningBalanceSource.MANUAL)
        val decBalance = repo.allMonthlyBalances.first().first { it.period == period }
        assertEquals(1_000_000L, decBalance.openingBalance)
    }

    @Test
    fun jsonBackupAndRestore_roundTripPreservesFullLedger() = runTest {
        val period = "2026-12"
        repo.loadPrdSection55TestScenario(period)

        val snapshotBefore = repo.exportFullSnapshot()
        val serialized = JsonBackupManager.serialize(snapshotBefore)
        val parsed = JsonBackupManager.parse(serialized)

        assertEquals(snapshotBefore.categories.size, parsed.snapshot.categories.size)
        assertEquals(5, parsed.snapshot.transactions.size)
        assertTrue(parsed.snapshot.monthlyBalances.any { it.period == period && it.openingBalance == 1_000_000L })

        // Clear test scenario and restore from JSON backup
        repo.clearTestData()
        assertEquals(0, repo.allActiveTransactions.first().size)

        repo.restoreFullSnapshot(parsed.snapshot, replaceExisting = true)
        val restoredTx = repo.allActiveTransactions.first()
        val restoredBalances = repo.allMonthlyBalances.first()
        val summary = LedgerCalculator.calculatePeriodSummary(
            periodKey = period,
            monthlyBalance = restoredBalances.first { it.period == period },
            allActiveTransactions = restoredTx,
        )
        assertEquals(5, summary.totalTransactions)
        assertEquals(3_700_000L, summary.closingBalance)
    }
}
