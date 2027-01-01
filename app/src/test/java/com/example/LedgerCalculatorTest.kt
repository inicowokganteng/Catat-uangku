package com.example

import com.example.ai.AiFinancialService
import com.example.ai.AssistantChatMessage
import com.example.data.export.CsvCodec
import com.example.data.local.BudgetEntity
import com.example.data.local.CatatUangkuDatabase
import com.example.data.local.MonthlyBalanceEntity
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.SettingsStore
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.BudgetAlertLevel
import com.example.domain.Formatters
import com.example.domain.LedgerCalculator
import com.example.ui.components.RupiahThousandVisualTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class LedgerCalculatorTest {

    @Test
    fun prdSection55And221_exactBalanceAndEditValidation() {
        val period = "2026-12"
        val opening = MonthlyBalanceEntity(
            period = period,
            month = 12,
            year = 2026,
            openingBalance = 1_000_000L,
            openingBalanceSource = OpeningBalanceSource.MANUAL.name,
        )

        val txGaji = TransactionEntity(
            id = "tx_1",
            type = TransactionType.INCOME.name,
            amount = 3_000_000L,
            categoryId = "cat_inc_gaji",
            categoryNameSnapshot = "Gaji",
            dateMillis = Formatters.dayStartMillis(2026, 12, 1),
            periodKey = period,
            description = "Gaji",
            createdAt = 1L,
        )
        val txUangMakan = TransactionEntity(
            id = "tx_2",
            type = TransactionType.INCOME.name,
            amount = 500_000L,
            categoryId = "cat_inc_uang_makan",
            categoryNameSnapshot = "Uang makan",
            dateMillis = Formatters.dayStartMillis(2026, 12, 2),
            periodKey = period,
            description = "Uang makan",
            createdAt = 2L,
        )
        val txTagihan = TransactionEntity(
            id = "tx_3",
            type = TransactionType.EXPENSE.name,
            amount = 300_000L,
            categoryId = "cat_exp_tagihan",
            categoryNameSnapshot = "Tagihan",
            dateMillis = Formatters.dayStartMillis(2026, 12, 3),
            periodKey = period,
            description = "Tagihan",
            createdAt = 3L,
        )
        val txBelanja = TransactionEntity(
            id = "tx_4",
            type = TransactionType.EXPENSE.name,
            amount = 400_000L,
            categoryId = "cat_exp_belanja",
            categoryNameSnapshot = "Belanja",
            dateMillis = Formatters.dayStartMillis(2026, 12, 4),
            periodKey = period,
            description = "Belanja",
            createdAt = 4L,
        )
        val txKesehatan = TransactionEntity(
            id = "tx_5",
            type = TransactionType.EXPENSE.name,
            amount = 100_000L,
            categoryId = "cat_exp_kesehatan",
            categoryNameSnapshot = "Kesehatan",
            dateMillis = Formatters.dayStartMillis(2026, 12, 5),
            periodKey = period,
            description = "Kesehatan",
            createdAt = 5L,
        )

        val initialList = listOf(txGaji, txUangMakan, txTagihan, txBelanja, txKesehatan)
        val summaryBefore = LedgerCalculator.calculatePeriodSummary(period, opening, initialList)

        assertEquals(1_000_000L, summaryBefore.openingBalance)
        assertEquals(3_500_000L, summaryBefore.totalIncome)
        assertEquals(800_000L, summaryBefore.totalExpense)
        assertEquals(3_700_000L, summaryBefore.closingBalance)
        assertEquals(4_000_000L, summaryBefore.runningBalanceById["tx_1"])
        assertEquals(4_500_000L, summaryBefore.runningBalanceById["tx_2"])
        assertEquals(4_200_000L, summaryBefore.runningBalanceById["tx_3"])
        assertEquals(3_800_000L, summaryBefore.runningBalanceById["tx_4"])
        assertEquals(3_700_000L, summaryBefore.runningBalanceById["tx_5"])

        // PRD 5.5 & 22.1 edit validation: Belanja changed from Rp400.000 to Rp500.000
        val editedList = initialList.map {
            if (it.id == "tx_4") it.copy(amount = 500_000L) else it
        }
        val summaryAfter = LedgerCalculator.calculatePeriodSummary(period, opening, editedList)

        assertEquals(5, summaryAfter.totalTransactions) // no duplicates
        assertEquals(3_500_000L, summaryAfter.totalIncome)
        assertEquals(900_000L, summaryAfter.totalExpense)
        assertEquals(3_600_000L, summaryAfter.closingBalance)
        assertEquals(3_700_000L, summaryAfter.runningBalanceById["tx_4"])
        assertEquals(3_600_000L, summaryAfter.runningBalanceById["tx_5"])
    }

    @Test
    fun softDelete_excludesFromActiveBalance() {
        val period = "2026-12"
        val opening = MonthlyBalanceEntity(period, 12, 2026, 1_000_000L)
        val activeTx = TransactionEntity(
            id = "a",
            type = TransactionType.EXPENSE.name,
            amount = 200_000L,
            categoryId = "cat_exp_belanja",
            categoryNameSnapshot = "Belanja",
            dateMillis = Formatters.dayStartMillis(2026, 12, 1),
            periodKey = period,
            description = "Belanja",
        )
        val deletedTx = activeTx.copy(id = "b", amount = 500_000L, deletedAt = 12345L)

        val summary = LedgerCalculator.calculatePeriodSummary(period, opening, listOf(activeTx, deletedTx))
        assertEquals(200_000L, summary.totalExpense)
        assertEquals(800_000L, summary.closingBalance)
    }

    @Test
    fun budgets_detect80And100PercentThresholds() {
        val period = "2026-12"
        val tx = TransactionEntity(
            id = "e1",
            type = TransactionType.EXPENSE.name,
            amount = 850_000L,
            categoryId = "cat_exp_belanja",
            categoryNameSnapshot = "Belanja",
            dateMillis = Formatters.dayStartMillis(2026, 12, 5),
            periodKey = period,
            description = "Supermarket",
        )
        val tx2 = TransactionEntity(
            id = "e2",
            type = TransactionType.EXPENSE.name,
            amount = 250_000L,
            categoryId = "cat_exp_hiburan",
            categoryNameSnapshot = "Hiburan",
            dateMillis = Formatters.dayStartMillis(2026, 12, 6),
            periodKey = period,
            description = "Bioskop",
        )
        val budgets = listOf(
            BudgetEntity(id = "b1", period = period, categoryId = "cat_exp_belanja", categoryNameSnapshot = "Belanja", limitAmount = 1_000_000L),
            BudgetEntity(id = "b2", period = period, categoryId = null, categoryNameSnapshot = "Total Pengeluaran Bulanan", limitAmount = 1_000_000L),
        )
        val statuses = LedgerCalculator.calculateBudgetStatuses(period, budgets, listOf(tx, tx2))
        val belanjaStatus = statuses.first { it.budget.id == "b1" }
        val totalStatus = statuses.first { it.budget.id == "b2" }

        assertEquals(BudgetAlertLevel.WARNING_80, belanjaStatus.alertLevel)
        assertEquals(150_000L, belanjaStatus.remainingAmount)
        assertEquals(BudgetAlertLevel.EXCEEDED_100, totalStatus.alertLevel)
        assertEquals(100_000L, totalStatus.overBudgetAmount)
    }

    @Test
    fun csvValidation_rejectsInvalidRowsAndDetectsDuplicates() {
        val existing = listOf(
            TransactionEntity(
                id = "ex1",
                type = TransactionType.EXPENSE.name,
                amount = 25_000L,
                categoryId = "cat_exp_belanja",
                categoryNameSnapshot = "Belanja",
                dateMillis = Formatters.parseIsoDateOrNull("2026-12-10")!!,
                periodKey = "2026-12",
                description = "Makan siang",
            ),
        )
        val rawCsv = """
            Tanggal,Jenis,Deskripsi,Kategori,Nominal,Catatan
            2026-12-10,Pengeluaran,Makan siang,Belanja,25000,Duplikat
            2026-12-11,Pemasukan,Bonus proyek,Bonus,500000,Valid
            tanggal-salah,Pengeluaran,Error row,Belanja,-100,Invalid
        """.trimIndent()

        val table = CsvCodec.parseCsv(rawCsv)
        val mapping = CsvCodec.guessMapping(table.headers)
        val preview = CsvCodec.validateAndPreview(
            table = table,
            mapping = mapping,
            categories = CatatUangkuDatabase.defaultCategories(),
            categoryOverrides = emptyMap(),
            existingActiveTransactions = existing,
        )
        assertEquals(2, preview.validRows.size)
        assertEquals(1, preview.errorRows.size)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.importableTransactions.size)
        assertEquals("Bonus proyek", preview.importableTransactions.first().description)
    }

    @Test
    fun csvValidation_skipsIntraCsvDuplicatesAndAllowsDistinctSameDayRows() {
        val existing = listOf(
            TransactionEntity(
                id = "ex1",
                type = TransactionType.EXPENSE.name,
                amount = 25_000L,
                categoryId = "cat_exp_transport",
                categoryNameSnapshot = "Transport",
                dateMillis = Formatters.parseIsoDateOrNull("2026-12-10")!!,
                periodKey = "2026-12",
                description = "Parkir",
            ),
        )
        val rawCsv = """
            Tanggal,Jenis,Deskripsi,Kategori,Nominal,Catatan
            2026-12-10,Pengeluaran,Parkir,Transport,25000,Sudah ada
            2026-12-10,Pengeluaran,Kopi Susu,Makan,25000.00,Beda deskripsi di hari sama
            2026-12-10,Pengeluaran,  kopi   susu ,Makan,25.000,Duplikat intra-CSV
            2026-12-12,Pengeluaran,Nominal Negatif,Lainnya,-5000,Harus gagal validasi
        """.trimIndent()

        val table = CsvCodec.parseCsv(rawCsv)
        val mapping = CsvCodec.guessMapping(table.headers)
        val preview = CsvCodec.validateAndPreview(
            table = table,
            mapping = mapping,
            categories = CatatUangkuDatabase.defaultCategories(),
            categoryOverrides = emptyMap(),
            existingActiveTransactions = existing,
        )

        assertEquals(3, preview.validRows.size)
        assertEquals(1, preview.errorRows.size)
        assertEquals(2, preview.duplicateCount)
        assertEquals(1, preview.importableTransactions.size)
        assertEquals("Kopi Susu", preview.importableTransactions.first().description)
        assertEquals(25_000L, preview.importableTransactions.first().amount)

        // Batch-level deduplication also prevents double-inserting the same batch
        val batchCheck = CsvCodec.filterOutDuplicates(
            incoming = preview.importableTransactions + preview.importableTransactions,
            existingActive = existing,
        )
        assertEquals(1, batchCheck.uniqueTransactions.size)
        assertEquals(1, batchCheck.skippedDuplicateCount)
    }

    @Test
    fun aiAssistantHistory_dropsLeadingModelWelcomeAndEnforcesStrictAlternation() {
        val rawHistory = listOf(
            AssistantChatMessage(isUser = false, text = "Halo! Saya App Assistant."),
            AssistantChatMessage(isUser = true, text = "Pertanyaan 1"),
            AssistantChatMessage(isUser = true, text = "Pertanyaan 1 retry"),
            AssistantChatMessage(isUser = false, text = "Jawaban 1"),
            AssistantChatMessage(isUser = true, text = "Pertanyaan 2 tanpa jawaban (gagal jaringan)"),
        )
        val sanitized = AiFinancialService.sanitizeAssistantHistory(rawHistory, maxMessages = 8)
        assertEquals(2, sanitized.size)
        assertTrue(sanitized[0].isUser)
        assertEquals("Pertanyaan 1 retry", sanitized[0].text)
        assertFalse(sanitized[1].isUser)
        assertEquals("Jawaban 1", sanitized[1].text)

        // Welcome message only -> empty history so first turn sent to Gemini is user
        val welcomeOnly = AiFinancialService.sanitizeAssistantHistory(
            listOf(AssistantChatMessage(isUser = false, text = "Halo!")),
        )
        assertTrue(welcomeOnly.isEmpty())
    }

    @Test
    fun smartInputJsonExtractor_stripsMarkdownFencesAndProse() {
        val fenced = "Berikut hasilnya:\n```json\n{\"amount\": 25000, \"type\": \"EXPENSE\"}\n```"
        val extracted = AiFinancialService.extractJsonObject(fenced)
        assertEquals("{\"amount\": 25000, \"type\": \"EXPENSE\"}", extracted)
    }

    @Test
    fun datePickerUtcConversion_preservesExactDateInNegativeTimezone() {
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val expectedLocal = Formatters.dayStartMillis(2026, 12, 1)
            val utcPickerMillis = Formatters.localMillisToUtcDatePickerMillis(expectedLocal)
            val roundTripped = Formatters.utcDatePickerMillisToLocalNoon(utcPickerMillis)
            assertEquals("2026-12-01", Formatters.formatIsoDate(roundTripped))
            assertEquals("2026-12", Formatters.periodKeyFromMillis(roundTripped))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun pinVerification_matchesAndRejectsCorrectly() {
        val hash = SettingsStore.hashPin("123456")
        assertTrue(SettingsStore.verifyPin("123456", hash))
        assertFalse(SettingsStore.verifyPin("654321", hash))
    }

    @Test
    fun rupiahVisualTransformation_formatsThousandDotsAndPreservesMovableCursorOffsets() {
        val samples = mapOf(
            "" to "",
            "5" to "5",
            "250" to "250",
            "1500" to "1.500",
            "25000" to "25.000",
            "500000" to "500.000",
            "1500000" to "1.500.000",
            "1234567890" to "1.234.567.890",
        )
        samples.forEach { (raw, expected) ->
            val result = RupiahThousandVisualTransformation.buildTransformation(raw)
            assertEquals(expected, result.formatted)
            assertEquals(raw.length + 1, result.originalToTransformed.size)
            assertEquals(expected.length + 1, result.transformedToOriginal.size)
            assertEquals(0, result.originalToTransformed.first())
            assertEquals(expected.length, result.originalToTransformed.last())
            assertEquals(0, result.transformedToOriginal.first())
            assertEquals(raw.length, result.transformedToOriginal.last())
            // Monotonicity + valid bounds invariant required by Compose OffsetMapping
            for (i in 1 until result.originalToTransformed.size) {
                assertTrue(result.originalToTransformed[i] >= result.originalToTransformed[i - 1])
            }
            for (i in 1 until result.transformedToOriginal.size) {
                assertTrue(result.transformedToOriginal[i] >= result.transformedToOriginal[i - 1])
            }
        }

        // Verify exact mid-string cursor editing on "1.500.000" (raw "1500000")
        val million = RupiahThousandVisualTransformation.buildTransformation("1500000")
        assertEquals(1, million.transformedToOriginal[1]) // "1|.500.000" -> after '1'
        assertEquals(1, million.transformedToOriginal[2]) // "1.|500.000" -> before '5' (same boundary!)
        assertEquals(2, million.transformedToOriginal[3]) // "1.5|00.000" -> after '5'
        assertEquals(3, million.originalToTransformed[2]) // raw index 2 -> "1.5|00.000"
    }

    @Test
    fun continuousCarryForward_accumulatesAcrossMonthsAndSkippedMonthsWithoutReset() {
        val decOpening = MonthlyBalanceEntity(
            period = "2026-12",
            month = 12,
            year = 2026,
            openingBalance = 1_000_000L,
            openingBalanceSource = OpeningBalanceSource.MANUAL.name,
        )
        val txs = listOf(
            TransactionEntity(
                id = "dec_inc",
                type = TransactionType.INCOME.name,
                amount = 3_500_000L,
                categoryId = "c_inc",
                categoryNameSnapshot = "Gaji",
                dateMillis = Formatters.dayStartMillis(2026, 12, 1),
                periodKey = "2026-12",
                description = "Gaji Des",
            ),
            TransactionEntity(
                id = "dec_exp",
                type = TransactionType.EXPENSE.name,
                amount = 800_000L,
                categoryId = "c_exp",
                categoryNameSnapshot = "Makanan",
                dateMillis = Formatters.dayStartMillis(2026, 12, 10),
                periodKey = "2026-12",
                description = "Makan Des",
            ),
            // Skip 2027-01 completely (no transactions, no balance record), then spend in 2027-02
            TransactionEntity(
                id = "feb_exp",
                type = TransactionType.EXPENSE.name,
                amount = 500_000L,
                categoryId = "c_exp",
                categoryNameSnapshot = "Makanan",
                dateMillis = Formatters.dayStartMillis(2027, 2, 5),
                periodKey = "2027-02",
                description = "Makan Feb",
            ),
        )

        // 2026-12: 1.000.000 + 3.500.000 - 800.000 = 3.700.000
        val decSummary = LedgerCalculator.calculatePeriodSummaryWithCarryForward("2026-12", listOf(decOpening), txs)
        assertEquals(1_000_000L, decSummary.openingBalance)
        assertEquals(3_700_000L, decSummary.closingBalance)

        // 2027-01 (no record, no tx): MUST NOT reset to 0; automatically carries forward 3.700.000
        val janSummary = LedgerCalculator.calculatePeriodSummaryWithCarryForward("2027-01", listOf(decOpening), txs)
        assertEquals(3_700_000L, janSummary.openingBalance)
        assertEquals(3_700_000L, janSummary.closingBalance)
        assertEquals(OpeningBalanceSource.CARRY_FORWARD, janSummary.openingBalanceSource)

        // 2027-02 (after empty Jan): automatically carries forward 3.700.000 -> 3.700.000 - 500.000 = 3.200.000
        val febSummary = LedgerCalculator.calculatePeriodSummaryWithCarryForward("2027-02", listOf(decOpening), txs)
        assertEquals(3_700_000L, febSummary.openingBalance)
        assertEquals(3_200_000L, febSummary.closingBalance)

        // Monthly history also carries forward continuously
        val history = LedgerCalculator.calculateMonthlyHistory(txs, listOf(decOpening))
        val febHistory = history.first { it.periodKey == "2027-02" }
        assertEquals(3_700_000L, febHistory.openingBalance)
        assertEquals(3_200_000L, febHistory.closingBalance)

        // Manual override in 2027-02 acts as a new anchor for 2027-03 without altering 2026-12
        val febManual = MonthlyBalanceEntity(
            period = "2027-02",
            month = 2,
            year = 2027,
            openingBalance = 2_000_000L,
            openingBalanceSource = OpeningBalanceSource.MANUAL.name,
        )
        val marSummary = LedgerCalculator.calculatePeriodSummaryWithCarryForward(
            periodKey = "2027-03",
            allMonthlyBalances = listOf(decOpening, febManual),
            allActiveTransactions = txs,
        )
        assertEquals(1_500_000L, marSummary.openingBalance)
        assertEquals(1_500_000L, marSummary.closingBalance)
    }
}
