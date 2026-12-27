package com.example.domain

import com.example.data.local.DebtReceivableEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import org.json.JSONArray
import org.json.JSONObject

enum class AuditDateRangePreset(val label: String) {
    CURRENT_MONTH("Bulan Berjalan"),
    LAST_2_MONTHS("2 Bulan Terakhir"),
    CUSTOM("Custom Tanggal"),
}

data class AuditDateRange(
    val preset: AuditDateRangePreset,
    val startMillis: Long,
    val endMillis: Long,
    val startDateIso: String,
    val endDateIso: String,
    val label: String,
    val rangeKey: String,
)

data class MicroLeakCluster(
    val id: String = "",
    val patternLabel: String,
    val categoryName: String,
    val count: Int,
    val totalAmount: Long,
    val averageAmount: Long,
    val isSilentFee: Boolean = false,
)

data class OutlierTransactionSignal(
    val dateIso: String,
    val categoryName: String,
    val description: String,
    val amount: Long,
    val ratioToAverage: Double,
)

data class ImpulsiveBurstDaySignal(
    val dateIso: String,
    val transactionCount: Int,
    val totalAmount: Long,
    val topCategories: String,
    val ratioToDailyAverage: Double,
)

data class CategoryPeriodDelta(
    val categoryName: String,
    val currentAmount: Long,
    val currentCount: Int,
    val previousAmount: Long,
    val deltaAmount: Long,
    val deltaPercent: Double?,
)

data class DeterministicHealthAssessment(
    val healthScore: Int = 70,
    val healthGrade: String = "Sehat",
    val leakRiskLevel: LeakRiskLevel = LeakRiskLevel.LOW,
    val verifiedLeakTotalRp: Long = 0L,
    val verifiedLeakSharePercent: Double = 0.0,
    val expenseToIncomePercent: Double? = null,
    val debtServiceRatioPercent: Double? = null,
    val maxRealisticSavingsCapRp: Long = 0L,
    val recommendedSavingsPotentialRp: Long = 0L,
    val pillarSummary: String = "",
)

data class AuditRangeSnapshot(
    val range: AuditDateRange,
    val transactions: List<TransactionEntity>,
    val totalIncome: Long,
    val totalExpense: Long,
    val netCashflow: Long,
    val savingsRatePercent: Double?,
    val incomeCount: Int,
    val expenseCount: Int,
    val daySpan: Int,
    val activeExpenseDays: Int,
    val averageDailyExpense: Long,
    val weekdayExpense: Long,
    val weekendExpense: Long,
    val weekendSharePercent: Double,
    val incomeBreakdown: List<CategoryBreakdown>,
    val expenseBreakdown: List<CategoryBreakdown>,
    val peakExpenseDay: DailyTotalPoint?,
    val previousRangeLabel: String,
    val hasPreviousData: Boolean,
    val previousIncome: Long,
    val previousExpense: Long,
    val incomeDeltaPercent: Double?,
    val expenseDeltaPercent: Double?,
    val microLeakClusters: List<MicroLeakCluster>,
    val outlierExpenses: List<OutlierTransactionSignal>,
    val duplicateHints: List<String>,
    val budgets: List<BudgetStatus>,
    val savingsGoals: List<SavingsGoalEntity>,
    val debts: List<DebtReceivableEntity>,
    val debtPaidById: Map<String, Long>,
    val dataFingerprint: String,
    val categoryDeltas: List<CategoryPeriodDelta> = emptyList(),
    val impulsiveBurstDays: List<ImpulsiveBurstDaySignal> = emptyList(),
    val earlyHalfExpenseSharePercent: Double = 0.0,
    val debtPaidInRangeRp: Long = 0L,
    val deterministicHealth: DeterministicHealthAssessment = DeterministicHealthAssessment(),
) {
    val totalTransactions: Int get() = transactions.size
    val activeDebtsCount: Int get() = debts.count { !it.isSettled }
}

enum class LeakRiskLevel(val labelId: String) {
    LOW("Rendah"),
    MEDIUM("Sedang"),
    HIGH("Tinggi"),
    ;

    companion object {
        fun fromRaw(raw: String): LeakRiskLevel = when (raw.trim().uppercase()) {
            "HIGH", "TINGGI" -> HIGH
            "MEDIUM", "SEDANG" -> MEDIUM
            else -> LOW
        }
    }
}

data class AuditLeakItem(
    val title: String,
    val category: String,
    val frequencyLabel: String,
    val totalAmountRp: Long,
    val analysis: String,
    val savingTip: String,
)

data class AuditExpenseCategoryReview(
    val category: String,
    val totalAmountRp: Long,
    val sharePercent: Double,
    val statusTag: String,
    val insight: String,
)

data class AuditAnomalyItem(
    val title: String,
    val verificationTag: String,
    val severity: String,
    val reference: String,
    val detail: String,
)

data class AuditFinancialPosition(
    val budgetReview: String,
    val savingsReview: String,
    val debtReceivableReview: String,
)

data class AuditRecommendationItem(
    val priority: Int,
    val title: String,
    val targetSavingsRp: Long,
    val actionStep: String,
    val impact: String,
)

data class StructuredAuditReport(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val rangePreset: String,
    val rangeLabel: String,
    val rangeKey: String,
    val startDateIso: String,
    val endDateIso: String,
    val analyzedTransactionCount: Int,
    val totalTransactionCount: Int,
    val batchCount: Int,
    val totalIncomeRp: Long,
    val totalExpenseRp: Long,
    val netCashflowRp: Long,
    val savingsRatePercent: Double?,
    val healthScore: Int,
    val healthGrade: String,
    val leakRiskLevel: LeakRiskLevel,
    val estimatedSavingsPotentialRp: Long,
    val executiveSummary: String,
    val moneyLeaks: List<AuditLeakItem>,
    val spendingOverview: String,
    val spendingBreakdown: List<AuditExpenseCategoryReview>,
    val anomalies: List<AuditAnomalyItem>,
    val financialPosition: AuditFinancialPosition,
    val recommendations: List<AuditRecommendationItem>,
    val encouragingClosing: String,
    val modelsTriedSummary: String,
) {
    val coveragePercent: Int
        get() = if (totalTransactionCount <= 0) 100 else {
            ((analyzedTransactionCount * 100.0) / totalTransactionCount).toInt().coerceIn(0, 100)
        }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

object DeepAuditReportCodec {

    fun encode(report: StructuredAuditReport): String {
        val root = JSONObject()
        root.put("schemaVersion", report.schemaVersion)
        root.put("rangePreset", report.rangePreset)
        root.put("rangeLabel", report.rangeLabel)
        root.put("rangeKey", report.rangeKey)
        root.put("startDateIso", report.startDateIso)
        root.put("endDateIso", report.endDateIso)
        root.put("analyzedTransactionCount", report.analyzedTransactionCount)
        root.put("totalTransactionCount", report.totalTransactionCount)
        root.put("batchCount", report.batchCount)
        root.put("totalIncomeRp", report.totalIncomeRp)
        root.put("totalExpenseRp", report.totalExpenseRp)
        root.put("netCashflowRp", report.netCashflowRp)
        if (report.savingsRatePercent != null) {
            root.put("savingsRatePercent", report.savingsRatePercent)
        } else {
            root.put("savingsRatePercent", JSONObject.NULL)
        }
        root.put("healthScore", report.healthScore.coerceIn(0, 100))
        root.put("healthGrade", report.healthGrade)
        root.put("leakRiskLevel", report.leakRiskLevel.name)
        root.put("estimatedSavingsPotentialRp", report.estimatedSavingsPotentialRp.coerceAtLeast(0L))
        root.put("executiveSummary", report.executiveSummary)

        val leaksArr = JSONArray()
        report.moneyLeaks.forEach { item ->
            leaksArr.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("category", item.category)
                    put("frequencyLabel", item.frequencyLabel)
                    put("totalAmountRp", item.totalAmountRp)
                    put("analysis", item.analysis)
                    put("savingTip", item.savingTip)
                },
            )
        }
        root.put("moneyLeaks", leaksArr)

        root.put("spendingOverview", report.spendingOverview)
        val spendingArr = JSONArray()
        report.spendingBreakdown.forEach { item ->
            spendingArr.put(
                JSONObject().apply {
                    put("category", item.category)
                    put("totalAmountRp", item.totalAmountRp)
                    put("sharePercent", item.sharePercent)
                    put("statusTag", item.statusTag)
                    put("insight", item.insight)
                },
            )
        }
        root.put("spendingBreakdown", spendingArr)

        val anomaliesArr = JSONArray()
        report.anomalies.forEach { item ->
            anomaliesArr.put(
                JSONObject().apply {
                    put("title", item.title)
                    put("verificationTag", item.verificationTag)
                    put("severity", item.severity)
                    put("reference", item.reference)
                    put("detail", item.detail)
                },
            )
        }
        root.put("anomalies", anomaliesArr)

        root.put(
            "financialPosition",
            JSONObject().apply {
                put("budgetReview", report.financialPosition.budgetReview)
                put("savingsReview", report.financialPosition.savingsReview)
                put("debtReceivableReview", report.financialPosition.debtReceivableReview)
            },
        )

        val recsArr = JSONArray()
        report.recommendations.forEach { item ->
            recsArr.put(
                JSONObject().apply {
                    put("priority", item.priority)
                    put("title", item.title)
                    put("targetSavingsRp", item.targetSavingsRp)
                    put("actionStep", item.actionStep)
                    put("impact", item.impact)
                },
            )
        }
        root.put("recommendations", recsArr)

        root.put("encouragingClosing", report.encouragingClosing)
        root.put("modelsTriedSummary", report.modelsTriedSummary)
        return root.toString()
    }

    fun decodeOrNull(raw: String): StructuredAuditReport? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val root = JSONObject(trimmed)
            val version = root.optInt("schemaVersion", 0)
            if (version < 2) return null

            val leaks = root.optJSONArray("moneyLeaks").toObjectList { obj ->
                AuditLeakItem(
                    title = obj.optString("title", "Kebocoran Terdeteksi"),
                    category = obj.optString("category", "Umum"),
                    frequencyLabel = obj.optString("frequencyLabel", "-"),
                    totalAmountRp = obj.optLong("totalAmountRp", 0L).coerceAtLeast(0L),
                    analysis = obj.optString("analysis", ""),
                    savingTip = obj.optString("savingTip", ""),
                )
            }

            val spending = root.optJSONArray("spendingBreakdown").toObjectList { obj ->
                AuditExpenseCategoryReview(
                    category = obj.optString("category", "Lainnya"),
                    totalAmountRp = obj.optLong("totalAmountRp", 0L).coerceAtLeast(0L),
                    sharePercent = obj.optDouble("sharePercent", 0.0),
                    statusTag = obj.optString("statusTag", "Terpantau"),
                    insight = obj.optString("insight", ""),
                )
            }

            val anomalies = root.optJSONArray("anomalies").toObjectList { obj ->
                AuditAnomalyItem(
                    title = obj.optString("title", "Anomali Transaksi"),
                    verificationTag = obj.optString("verificationTag", "[INDIKASI / PERLU VERIFIKASI]"),
                    severity = obj.optString("severity", "MEDIUM"),
                    reference = obj.optString("reference", "-"),
                    detail = obj.optString("detail", ""),
                )
            }

            val posObj = root.optJSONObject("financialPosition") ?: JSONObject()
            val position = AuditFinancialPosition(
                budgetReview = posObj.optString("budgetReview", "Belum ada data anggaran untuk dievaluasi."),
                savingsReview = posObj.optString("savingsReview", "Belum ada target tabungan aktif."),
                debtReceivableReview = posObj.optString("debtReceivableReview", "Tidak ada catatan utang/piutang aktif."),
            )

            val recs = root.optJSONArray("recommendations").toObjectList { obj ->
                AuditRecommendationItem(
                    priority = obj.optInt("priority", 1),
                    title = obj.optString("title", "Langkah Penghematan"),
                    targetSavingsRp = obj.optLong("targetSavingsRp", 0L).coerceAtLeast(0L),
                    actionStep = obj.optString("actionStep", ""),
                    impact = obj.optString("impact", ""),
                )
            }.sortedBy { it.priority }

            val savingsRate = if (root.isNull("savingsRatePercent")) {
                null
            } else {
                root.optDouble("savingsRatePercent", Double.NaN).takeIf { !it.isNaN() }
            }

            StructuredAuditReport(
                schemaVersion = version,
                rangePreset = root.optString("rangePreset", AuditDateRangePreset.CURRENT_MONTH.name),
                rangeLabel = root.optString("rangeLabel", ""),
                rangeKey = root.optString("rangeKey", ""),
                startDateIso = root.optString("startDateIso", ""),
                endDateIso = root.optString("endDateIso", ""),
                analyzedTransactionCount = root.optInt("analyzedTransactionCount", 0),
                totalTransactionCount = root.optInt("totalTransactionCount", 0),
                batchCount = root.optInt("batchCount", 1).coerceAtLeast(1),
                totalIncomeRp = root.optLong("totalIncomeRp", 0L),
                totalExpenseRp = root.optLong("totalExpenseRp", 0L),
                netCashflowRp = root.optLong("netCashflowRp", 0L),
                savingsRatePercent = savingsRate,
                healthScore = root.optInt("healthScore", 50).coerceIn(0, 100),
                healthGrade = root.optString("healthGrade", "Stabil"),
                leakRiskLevel = LeakRiskLevel.fromRaw(root.optString("leakRiskLevel", "MEDIUM")),
                estimatedSavingsPotentialRp = root.optLong("estimatedSavingsPotentialRp", 0L).coerceAtLeast(0L),
                executiveSummary = root.optString("executiveSummary", ""),
                moneyLeaks = leaks,
                spendingOverview = root.optString("spendingOverview", ""),
                spendingBreakdown = spending,
                anomalies = anomalies,
                financialPosition = position,
                recommendations = recs,
                encouragingClosing = root.optString("encouragingClosing", ""),
                modelsTriedSummary = root.optString("modelsTriedSummary", ""),
            )
        }.getOrNull()
    }

    fun buildFollowUpContext(report: StructuredAuditReport): String = buildString {
        appendLine("Rentang Audit: ${report.rangeLabel} (${report.startDateIso} s.d. ${report.endDateIso})")
        appendLine("Cakupan: ${report.coveragePercent}% (${report.analyzedTransactionCount}/${report.totalTransactionCount} transaksi)")
        appendLine("Pemasukan: ${Formatters.formatRupiah(report.totalIncomeRp)} | Pengeluaran: ${Formatters.formatRupiah(report.totalExpenseRp)} | Selisih Kas: ${Formatters.formatRupiah(report.netCashflowRp)}")
        appendLine("Skor Kesehatan: ${report.healthScore}/100 (${report.healthGrade}) | Risiko Kebocoran: ${report.leakRiskLevel.labelId} | Potensi Hemat: ${Formatters.formatRupiah(report.estimatedSavingsPotentialRp)}")
        appendLine("Ringkasan Eksekutif: ${report.executiveSummary}")
        if (report.moneyLeaks.isNotEmpty()) {
            appendLine("Temuan Kebocoran Dana:")
            report.moneyLeaks.forEach {
                appendLine("- ${it.title} (${it.category}, ${it.frequencyLabel}, ${Formatters.formatRupiah(it.totalAmountRp)}): ${it.analysis} | Saran: ${it.savingTip}")
            }
        }
        if (report.spendingBreakdown.isNotEmpty()) {
            appendLine("Pos Pengeluaran Utama:")
            report.spendingBreakdown.forEach {
                appendLine("- ${it.category}: ${Formatters.formatRupiah(it.totalAmountRp)} (${Formatters.formatPercent(it.sharePercent)}) [${it.statusTag}] - ${it.insight}")
            }
        }
        if (report.anomalies.isNotEmpty()) {
            appendLine("Anomali & Pola:")
            report.anomalies.forEach {
                appendLine("- ${it.verificationTag} ${it.title} (${it.reference}): ${it.detail}")
            }
        }
        appendLine("Anggaran: ${report.financialPosition.budgetReview}")
        appendLine("Tabungan: ${report.financialPosition.savingsReview}")
        appendLine("Utang/Piutang: ${report.financialPosition.debtReceivableReview}")
        if (report.recommendations.isNotEmpty()) {
            appendLine("Rekomendasi Prioritas:")
            report.recommendations.forEach {
                appendLine("- #${it.priority} ${it.title} (Target hemat ${Formatters.formatRupiah(it.targetSavingsRp)}): ${it.actionStep}")
            }
        }
    }

    private fun <T> JSONArray?.toObjectList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val result = ArrayList<T>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            result.add(mapper(obj))
        }
        return result
    }
}
