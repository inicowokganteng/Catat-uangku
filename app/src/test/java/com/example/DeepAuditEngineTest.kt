package com.example

import com.example.ai.AiFinancialService
import com.example.data.export.JsonBackupManager
import com.example.data.local.AiAuditReportEntity
import com.example.data.local.BudgetEntity
import com.example.data.local.DebtInstallmentEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.DebtType
import com.example.data.local.LightAiModelOption
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.repository.FullDatabaseSnapshot
import com.example.domain.AuditAnomalyItem
import com.example.domain.AuditDateRangePreset
import com.example.domain.AuditExpenseCategoryReview
import com.example.domain.AuditFinancialPosition
import com.example.domain.AuditLeakItem
import com.example.domain.AuditRangeCalculator
import com.example.domain.AuditRecommendationItem
import com.example.domain.DeepAuditReportCodec
import com.example.domain.Formatters
import com.example.domain.LeakRiskLevel
import com.example.domain.StructuredAuditReport
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeepAuditEngineTest {

    @Test
    fun supportedThreeModelCascadeOrderAndNinetySecondTimeoutAreConfigured() {
        assertEquals(
            listOf(
                LightAiModelOption.HYDROGEN,
                LightAiModelOption.FLASH_38,
                LightAiModelOption.FLASH_LITE_35,
            ),
            AiFinancialService.AUDIT_MODEL_CASCADE,
        )
        assertEquals(
            listOf(
                LightAiModelOption.FLASH_38,
                LightAiModelOption.HYDROGEN,
                LightAiModelOption.FLASH_LITE_35,
            ),
            AiFinancialService.orderedAuditCascade(LightAiModelOption.FLASH_38),
        )
        assertEquals(90_000L, AiFinancialService.AUDIT_MODEL_TIMEOUT_MS)
    }

    @Test
    fun customRangeAutoSwapsAndCaptures100PercentOf250Transactions() {
        val start = Formatters.dayStartMillis(2026, 11, 1)
        val end = Formatters.dayStartMillis(2026, 12, 24)
        // Intentionally pass reversed dates to verify auto-swap
        val range = AuditRangeCalculator.customRange(end, start)
        assertEquals(AuditDateRangePreset.CUSTOM, range.preset)
        assertEquals("2026-11-01", range.startDateIso)
        assertEquals("2026-12-24", range.endDateIso)

        val txs = (1..250).map { i ->
            val month = if (i <= 125) 11 else 12
            val day = ((i - 1) % 24) + 1
            val isIncome = i % 25 == 0
            val amount = when {
                isIncome -> 2_000_000L
                i == 201 -> 1_850_000L // statistical outlier expense
                else -> 35_000L // recurring micro leak
            }
            TransactionEntity(
                id = "tx_$i",
                type = if (isIncome) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                amount = amount,
                categoryId = if (isIncome) "cat_inc" else "cat_coffee",
                categoryNameSnapshot = if (isIncome) "Gaji" else "Makan & Kopi",
                dateMillis = Formatters.dayStartMillis(2026, month, day),
                periodKey = Formatters.periodKey(2026, month),
                description = if (isIncome) "Gaji" else if (i == 201) "Servis Mendadak" else "Kopi Susu Harian",
            )
        }

        val budgets = listOf(
            BudgetEntity(
                id = "b_nov",
                period = "2026-11",
                categoryId = "cat_coffee",
                categoryNameSnapshot = "Makan & Kopi",
                limitAmount = 2_000_000L,
            ),
            BudgetEntity(
                id = "b_dec",
                period = "2026-12",
                categoryId = "cat_coffee",
                categoryNameSnapshot = "Makan & Kopi",
                limitAmount = 2_000_000L,
            ),
        )
        val goals = listOf(
            SavingsGoalEntity(id = "g1", name = "Dana Darurat", targetAmount = 10_000_000L, currentAmount = 4_000_000L),
        )
        val debts = listOf(
            DebtReceivableEntity(
                id = "d1",
                type = DebtType.DEBT.name,
                counterpartyName = "Budi",
                principalAmount = 1_500_000L,
                recordDateMillis = Formatters.dayStartMillis(2026, 11, 15),
            ),
        )
        val installments = listOf(
            DebtInstallmentEntity(
                id = "inst1",
                debtId = "d1",
                amount = 500_000L,
                paidDateMillis = Formatters.dayStartMillis(2026, 12, 10),
            ),
        )

        val snapshot = AuditRangeCalculator.buildSnapshot(
            range = range,
            allActiveTransactions = txs,
            allBudgets = budgets,
            savingsGoals = goals,
            debts = debts,
            debtInstallments = installments,
        )

        // 100% coverage verified — zero transactions dropped
        assertEquals(250, snapshot.totalTransactions)
        assertEquals(10, snapshot.incomeCount)
        assertEquals(240, snapshot.expenseCount)
        assertTrue(snapshot.microLeakClusters.isNotEmpty())
        assertTrue(snapshot.outlierExpenses.any { it.description == "Servis Mendadak" })
        assertEquals(2, snapshot.budgets.size)
        assertEquals(1, snapshot.savingsGoals.size)
        assertEquals(1, snapshot.debts.size)
        assertEquals(500_000L, snapshot.debtPaidById["d1"])
    }

    @Test
    fun structuredAuditReportCodecRoundTripAndLegacyFallback() {
        val original = StructuredAuditReport(
            rangePreset = AuditDateRangePreset.LAST_2_MONTHS.name,
            rangeLabel = "2 Bulan Terakhir (Nov 2026 – Des 2026)",
            rangeKey = "LAST_2_MONTHS:2026-11-01_2026-12-31",
            startDateIso = "2026-11-01",
            endDateIso = "2026-12-31",
            analyzedTransactionCount = 195,
            totalTransactionCount = 195,
            batchCount = 2,
            totalIncomeRp = 12_000_000L,
            totalExpenseRp = 8_500_000L,
            netCashflowRp = 3_500_000L,
            savingsRatePercent = 29.2,
            healthScore = 78,
            healthGrade = "Sehat",
            leakRiskLevel = LeakRiskLevel.MEDIUM,
            estimatedSavingsPotentialRp = 750_000L,
            executiveSummary = "Arus kas positif dengan beberapa kebocoran mikro yang mudah diperbaiki.",
            moneyLeaks = listOf(
                AuditLeakItem(
                    title = "Kopi & Ongkir Harian",
                    category = "Makan & Minum",
                    frequencyLabel = "18x transaksi",
                    totalAmountRp = 630_000L,
                    analysis = "Pembelian kecil berulang menggerus 7,4% pengeluaran.",
                    savingTip = "Batasi jajan kopi maksimal 3x/minggu untuk hemat Rp350.000.",
                ),
            ),
            spendingOverview = "Kebutuhan pokok terkendali, gaya hidup naik di akhir pekan.",
            spendingBreakdown = listOf(
                AuditExpenseCategoryReview(
                    category = "Makan & Minum",
                    totalAmountRp = 3_400_000L,
                    sharePercent = 40.0,
                    statusTag = "Dominan",
                    insight = "Pos terbesar namun masih bisa dioptimalkan.",
                ),
            ),
            anomalies = listOf(
                AuditAnomalyItem(
                    title = "Lonjakan Transaksi 15 Des",
                    verificationTag = "[FAKTA TERHITUNG]",
                    severity = "MEDIUM",
                    reference = "2026-12-15 • Servis Kendaraan Rp1.850.000",
                    detail = "Nominal 4,2x di atas rata-rata pengeluaran.",
                ),
            ),
            financialPosition = AuditFinancialPosition(
                budgetReview = "1 kategori mendekati batas 80%.",
                savingsReview = "Dana Darurat mencapai 40% dari target.",
                debtReceivableReview = "Sisa utang Rp1.000.000 sangat terjangkau dari surplus kas.",
            ),
            recommendations = listOf(
                AuditRecommendationItem(
                    priority = 1,
                    title = "Pangkas Kebocoran Kopi & Ongkir",
                    targetSavingsRp = 350_000L,
                    actionStep = "Siapkan kopi dari rumah di hari kerja.",
                    impact = "Mempercepat Dana Darurat 2 bulan lebih cepat.",
                ),
            ),
            encouragingClosing = "Konsistensi mencatat Anda luar biasa — langkah kecil ini akan terasa besar!",
            modelsTriedSummary = "Gemini 4 Hydrogen",
        )

        val encoded = DeepAuditReportCodec.encode(original)
        val decoded = DeepAuditReportCodec.decodeOrNull(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertEquals(100, decoded!!.coveragePercent)

        // Legacy v1 plain markdown must safely return null
        assertNull(DeepAuditReportCodec.decodeOrNull("1. Ringkasan Eksekutif\nSaldo Anda positif."))
    }

    @Test
    fun incomeOnlyRangeReportsZeroActiveExpenseDaysAndAccurateSingleDaySpan() {
        val singleDay = Formatters.dayStartMillis(2026, 12, 10)
        val range = AuditRangeCalculator.customRange(singleDay, singleDay)
        val tx = TransactionEntity(
            id = "inc_1",
            type = TransactionType.INCOME.name,
            amount = 5_000_000L,
            categoryId = "cat_inc",
            categoryNameSnapshot = "Gaji",
            dateMillis = singleDay,
            periodKey = "2026-12",
            description = "Gaji Bulanan",
        )
        val snapshot = AuditRangeCalculator.buildSnapshot(
            range = range,
            allActiveTransactions = listOf(tx),
            allBudgets = emptyList(),
            savingsGoals = emptyList(),
            debts = emptyList(),
            debtInstallments = emptyList(),
        )
        assertEquals(1, snapshot.daySpan)
        assertEquals(0, snapshot.activeExpenseDays)
        assertEquals(0L, snapshot.averageDailyExpense)
        assertEquals(5_000_000L, snapshot.netCashflow)
    }

    @Test
    fun cascadeErrorClassifierAdvancesOnMalformedJsonAndStopsOnAuthOrCancel() {
        assertTrue(AiFinancialService.isCascadeAdvanceableError(JSONException("Truncated JSON")))
        assertTrue(AiFinancialService.isCascadeAdvanceableError(IllegalStateException("Respons laporan kosong")))
        assertTrue(AiFinancialService.isCascadeAdvanceableError(RuntimeException("503 Service Unavailable")))

        assertFalse(AiFinancialService.isCascadeAdvanceableError(CancellationException("User cancelled")))
        assertFalse(AiFinancialService.isCascadeAdvanceableError(RuntimeException("Firebase App Check token is invalid")))
        assertFalse(AiFinancialService.isCascadeAdvanceableError(RuntimeException("HTTP 403 permission_denied")))
    }

    @Test
    fun jsonBackupRoundTripPreservesSavedAiAuditReports() {
        val report = AiAuditReportEntity(
            periodKey = "AUDIT_CURRENT_MONTH:2026-12-01_2026-12-31_1700000000000",
            reportMarkdown = "{\"schemaVersion\":2,\"healthScore\":82}",
            modelUsed = "gemini-4-hydrogen",
            dataFingerprint = "abc12345",
            generatedAt = 1_700_000_000_000L,
        )
        val snapshot = FullDatabaseSnapshot(
            categories = emptyList(),
            transactions = emptyList(),
            monthlyBalances = emptyList(),
            budgets = emptyList(),
            savingsGoals = emptyList(),
            debts = emptyList(),
            debtInstallments = emptyList(),
            recurring = emptyList(),
            aiAuditReports = listOf(report),
        )
        val json = JsonBackupManager.serialize(snapshot, exportedAtMillis = 1_700_000_123_000L)
        val restored = JsonBackupManager.parse(json)
        assertEquals(1, restored.snapshot.aiAuditReports.size)
        assertEquals(report, restored.snapshot.aiAuditReports.first())
    }

    @Test
    fun appCheckErrorClassifierDetectsDirectWrappedAndBackoffCauses() {
        assertTrue(AiFinancialService.isAppCheckError(RuntimeException("Firebase App Check token is invalid.")))
        assertTrue(
            AiFinancialService.isAppCheckError(
                RuntimeException("Server rejected request", IllegalStateException("AppCheck attestation failed")),
            ),
        )
        assertTrue(AiFinancialService.isAppCheckError(RuntimeException("Recaptcha client initialization failed")))
        assertTrue(AiFinancialService.isAppCheckError(RuntimeException("Too many attempts.")))
        assertFalse(AiFinancialService.isAppCheckError(RuntimeException("503 Service Unavailable")))
        assertFalse(AiFinancialService.isAppCheckError(JSONException("Malformed JSON")))
    }

    @Test
    fun appCheckRecoveryRetriesExactlyOnceAfterForcedTokenRefresh() = kotlinx.coroutines.test.runTest {
        var attempts = 0
        var refreshCalls = 0
        var resetCalls = 0

        val result = AiFinancialService.executeWithAppCheckRecovery(
            refreshToken = {
                refreshCalls++
                true
            },
            backoffDelayMs = 0L,
            onBeforeRetry = { resetCalls++ },
        ) {
            attempts++
            if (attempts == 1) {
                throw RuntimeException("Firebase App Check token is invalid.")
            }
            "RECOVERED_OK"
        }

        assertEquals("RECOVERED_OK", result)
        assertEquals(2, attempts)
        assertEquals(1, refreshCalls)
        assertEquals(1, resetCalls)
    }

    @Test
    fun appCheckRecoveryDoesNotRetryWhenRefreshFails() = kotlinx.coroutines.test.runTest {
        var attempts = 0
        var refreshCalls = 0
        var failed = false
        try {
            AiFinancialService.executeWithAppCheckRecovery(
                refreshToken = {
                    refreshCalls++
                    false
                },
                backoffDelayMs = 0L,
            ) {
                attempts++
                throw RuntimeException("Firebase App Check token is invalid.")
            }
        } catch (_: RuntimeException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(1, attempts)
        assertEquals(1, refreshCalls)
    }

    @Test
    fun appCheckRecoveryDoesNotRefreshOnNonAppCheckError() = kotlinx.coroutines.test.runTest {
        var refreshCalls = 0
        var failed = false
        try {
            AiFinancialService.executeWithAppCheckRecovery(
                refreshToken = {
                    refreshCalls++
                    true
                },
                backoffDelayMs = 0L,
            ) {
                throw IllegalStateException("Respons laporan kosong")
            }
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(0, refreshCalls)
    }
}
