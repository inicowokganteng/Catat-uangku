package com.example.domain

import com.example.data.local.BudgetEntity
import com.example.data.local.MonthlyBalanceEntity
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.security.MessageDigest
import java.util.Calendar
import kotlin.math.abs

data class CategoryBreakdown(
    val categoryName: String,
    val categoryId: String?,
    val type: TransactionType,
    val totalAmount: Long,
    val transactionCount: Int,
    val percentage: Double,
)

data class RunningTransactionItem(
    val transaction: TransactionEntity,
    val runningBalanceAfter: Long,
)

data class DailyTotalPoint(
    val label: String,
    val dayKey: String,
    val income: Long,
    val expense: Long,
)

data class PeriodSummary(
    val periodKey: String,
    val openingBalance: Long,
    val openingBalanceConfigured: Boolean,
    val openingBalanceSource: OpeningBalanceSource,
    val totalIncome: Long,
    val totalExpense: Long,
    val netCashflow: Long,
    val closingBalance: Long,
    val incomeCount: Int,
    val expenseCount: Int,
    val incomeBreakdown: List<CategoryBreakdown>,
    val expenseBreakdown: List<CategoryBreakdown>,
    val runningItemsChronological: List<RunningTransactionItem>,
    val runningBalanceById: Map<String, Long>,
    val dailyPoints: List<DailyTotalPoint>,
    val averageDailyExpense: Long,
    val peakExpenseDay: DailyTotalPoint?,
    val dataFingerprint: String,
) {
    val totalTransactions: Int get() = incomeCount + expenseCount
}

data class MonthlyHistoryItem(
    val periodKey: String,
    val openingBalance: Long,
    val totalIncome: Long,
    val totalExpense: Long,
    val closingBalance: Long,
    val transactionCount: Int,
)

data class PeriodComparison(
    val previousPeriodKey: String,
    val hasPreviousData: Boolean,
    val incomeDelta: Long,
    val incomeDeltaPercent: Double?,
    val expenseDelta: Long,
    val expenseDeltaPercent: Double?,
    val closingDelta: Long,
)

enum class BudgetAlertLevel { NORMAL, WARNING_80, EXCEEDED_100 }

data class BudgetStatus(
    val budget: BudgetEntity,
    val realizedAmount: Long,
    val remainingAmount: Long,
    val overBudgetAmount: Long,
    val usagePercent: Double,
    val alertLevel: BudgetAlertLevel,
)

enum class AnalyticsRange(val label: String) {
    DAILY("Harian"),
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
}

data class AnalyticsBucket(
    val label: String,
    val income: Long,
    val expense: Long,
)

/**
 * Single Source of Truth for all financial calculations in Catat Uangku.
 * Uses integer Rupiah (Long) to guarantee zero floating-point drift across
 * Dashboard, Transactions, Analytics, AI Auditor payload, CSV, and PDF.
 */
object LedgerCalculator {

    fun calculatePeriodSummary(
        periodKey: String,
        monthlyBalance: MonthlyBalanceEntity?,
        allActiveTransactions: List<TransactionEntity>,
    ): PeriodSummary {
        val periodTransactions = allActiveTransactions
            .filter { it.deletedAt == null && it.periodKey == periodKey }

        return buildSummary(
            periodKey = periodKey,
            openingBalance = monthlyBalance?.openingBalance ?: 0L,
            openingConfigured = monthlyBalance != null,
            openingSource = monthlyBalance?.source ?: OpeningBalanceSource.MANUAL,
            filteredTransactions = periodTransactions,
        )
    }

    /**
     * Calculates a period summary with continuous automatic balance accumulation across months:
     * - If the user explicitly saved a MANUAL opening balance for [periodKey], that manual anchor is respected.
     * - Otherwise (no record yet, or CARRY_FORWARD), the opening balance automatically carries forward
     *   the accumulated closing balance from all prior months (even across skipped empty months),
     *   so balance NEVER resets to Rp0 on month rollover.
     */
    fun calculatePeriodSummaryWithCarryForward(
        periodKey: String,
        allMonthlyBalances: List<MonthlyBalanceEntity>,
        allActiveTransactions: List<TransactionEntity>,
    ): PeriodSummary {
        val (effectiveOpening, configured, source) = resolveEffectiveOpeningBalance(
            periodKey = periodKey,
            allMonthlyBalances = allMonthlyBalances,
            allActiveTransactions = allActiveTransactions,
        )
        val periodTransactions = allActiveTransactions
            .filter { it.deletedAt == null && it.periodKey == periodKey }

        return buildSummary(
            periodKey = periodKey,
            openingBalance = effectiveOpening,
            openingConfigured = configured,
            openingSource = source,
            filteredTransactions = periodTransactions,
        )
    }

    fun resolveEffectiveOpeningBalance(
        periodKey: String,
        allMonthlyBalances: List<MonthlyBalanceEntity>,
        allActiveTransactions: List<TransactionEntity>,
    ): Triple<Long, Boolean, OpeningBalanceSource> {
        val currentRecord = allMonthlyBalances.firstOrNull { it.period == periodKey }
        if (currentRecord != null && currentRecord.source == OpeningBalanceSource.MANUAL) {
            return Triple(currentRecord.openingBalance, true, OpeningBalanceSource.MANUAL)
        }

        val activePriorTransactions = allActiveTransactions
            .filter { it.deletedAt == null && it.periodKey < periodKey }
        val priorBalances = allMonthlyBalances.filter { it.period < periodKey }

        if (activePriorTransactions.isEmpty() && priorBalances.isEmpty()) {
            return Triple(
                currentRecord?.openingBalance ?: 0L,
                currentRecord != null,
                currentRecord?.source ?: OpeningBalanceSource.MANUAL,
            )
        }

        val latestManualAnchor = priorBalances
            .filter { it.source == OpeningBalanceSource.MANUAL }
            .maxByOrNull { it.period }

        var accumulated = latestManualAnchor?.openingBalance ?: 0L
        val relevantTransactions = if (latestManualAnchor != null) {
            activePriorTransactions.filter { it.periodKey >= latestManualAnchor.period }
        } else {
            activePriorTransactions
        }
        for (tx in relevantTransactions) {
            val safeAmount = tx.amount.coerceAtLeast(0L)
            if (tx.transactionType == TransactionType.INCOME) {
                accumulated += safeAmount
            } else {
                accumulated -= safeAmount
            }
        }

        return Triple(accumulated, true, OpeningBalanceSource.CARRY_FORWARD)
    }

    fun calculateCustomRangeSummary(
        rangeKey: String,
        startMillis: Long?,
        endMillis: Long?,
        openingBalance: Long,
        openingConfigured: Boolean,
        allActiveTransactions: List<TransactionEntity>,
    ): PeriodSummary {
        val filtered = allActiveTransactions.filter { tx ->
            tx.deletedAt == null &&
                (startMillis == null || tx.dateMillis >= startMillis) &&
                (endMillis == null || tx.dateMillis <= endMillis)
        }
        return buildSummary(
            periodKey = rangeKey,
            openingBalance = openingBalance,
            openingConfigured = openingConfigured,
            openingSource = OpeningBalanceSource.MANUAL,
            filteredTransactions = filtered,
        )
    }

    private fun buildSummary(
        periodKey: String,
        openingBalance: Long,
        openingConfigured: Boolean,
        openingSource: OpeningBalanceSource,
        filteredTransactions: List<TransactionEntity>,
    ): PeriodSummary {
        // Deterministic chronological ordering for running balance (PRD 5.2 & 14.3)
        val chronological = filteredTransactions.sortedWith(
            compareBy<TransactionEntity> { it.dateMillis }
                .thenBy { it.createdAt }
                .thenBy { it.id },
        )

        var running = openingBalance
        var totalIncome = 0L
        var totalExpense = 0L
        var incomeCount = 0
        var expenseCount = 0
        val runningItems = ArrayList<RunningTransactionItem>(chronological.size)
        val runningMap = HashMap<String, Long>(chronological.size)

        for (tx in chronological) {
            val safeAmount = tx.amount.coerceAtLeast(0L)
            if (tx.transactionType == TransactionType.INCOME) {
                totalIncome += safeAmount
                incomeCount++
                running += safeAmount
            } else {
                totalExpense += safeAmount
                expenseCount++
                running -= safeAmount
            }
            runningItems.add(RunningTransactionItem(tx, running))
            runningMap[tx.id] = running
        }

        // Exact PRD Section 5.2 formula:
        // Saldo akhir = saldo awal + total pemasukan - total pengeluaran
        val closingBalance = openingBalance + totalIncome - totalExpense
        val netCashflow = totalIncome - totalExpense

        val incomeBreakdown = buildCategoryBreakdown(
            transactions = filteredTransactions.filter { it.transactionType == TransactionType.INCOME },
            type = TransactionType.INCOME,
            totalForType = totalIncome,
        )
        val expenseBreakdown = buildCategoryBreakdown(
            transactions = filteredTransactions.filter { it.transactionType == TransactionType.EXPENSE },
            type = TransactionType.EXPENSE,
            totalForType = totalExpense,
        )

        val dailyGroups = chronological.groupBy { Formatters.formatIsoDate(it.dateMillis) }
        val dailyPoints = dailyGroups.entries.sortedBy { it.key }.map { (dayKey, items) ->
            val inc = items.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
            val exp = items.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
            val dayLabel = dayKey.takeLast(2)
            DailyTotalPoint(label = dayLabel, dayKey = dayKey, income = inc, expense = exp)
        }

        val activeExpenseDays = dailyPoints.count { it.expense > 0L }
        val avgDailyExpense = if (activeExpenseDays > 0) totalExpense / activeExpenseDays else 0L
        val peakExpenseDay = dailyPoints.filter { it.expense > 0L }.maxByOrNull { it.expense }

        val fingerprint = computeFingerprint(periodKey, openingBalance, chronological)

        return PeriodSummary(
            periodKey = periodKey,
            openingBalance = openingBalance,
            openingBalanceConfigured = openingConfigured,
            openingBalanceSource = openingSource,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashflow = netCashflow,
            closingBalance = closingBalance,
            incomeCount = incomeCount,
            expenseCount = expenseCount,
            incomeBreakdown = incomeBreakdown,
            expenseBreakdown = expenseBreakdown,
            runningItemsChronological = runningItems,
            runningBalanceById = runningMap,
            dailyPoints = dailyPoints,
            averageDailyExpense = avgDailyExpense,
            peakExpenseDay = peakExpenseDay,
            dataFingerprint = fingerprint,
        )
    }

    private fun buildCategoryBreakdown(
        transactions: List<TransactionEntity>,
        type: TransactionType,
        totalForType: Long,
    ): List<CategoryBreakdown> {
        if (transactions.isEmpty()) return emptyList()
        return transactions
            .groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
            .map { (name, list) ->
                val sum = list.sumOf { it.amount.coerceAtLeast(0L) }
                // Zero-division safe (PRD Section 19.2)
                val pct = if (totalForType > 0L) (sum.toDouble() * 100.0) / totalForType.toDouble() else 0.0
                CategoryBreakdown(
                    categoryName = name,
                    categoryId = list.firstOrNull()?.categoryId,
                    type = type,
                    totalAmount = sum,
                    transactionCount = list.size,
                    percentage = pct,
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    fun calculateMonthlyHistory(
        allActiveTransactions: List<TransactionEntity>,
        allMonthlyBalances: List<MonthlyBalanceEntity>,
    ): List<MonthlyHistoryItem> {
        val periods = buildSet {
            addAll(allActiveTransactions.filter { it.deletedAt == null }.map { it.periodKey })
            addAll(allMonthlyBalances.map { it.period })
        }.sortedDescending()

        return periods.map { period ->
            val summary = calculatePeriodSummaryWithCarryForward(
                periodKey = period,
                allMonthlyBalances = allMonthlyBalances,
                allActiveTransactions = allActiveTransactions,
            )
            MonthlyHistoryItem(
                periodKey = period,
                openingBalance = summary.openingBalance,
                totalIncome = summary.totalIncome,
                totalExpense = summary.totalExpense,
                closingBalance = summary.closingBalance,
                transactionCount = summary.totalTransactions,
            )
        }
    }

    fun calculatePeriodComparison(
        current: PeriodSummary,
        previous: PeriodSummary?,
    ): PeriodComparison {
        val prevKey = Formatters.previousPeriodKey(current.periodKey)
        if (previous == null || (previous.totalTransactions == 0 && !previous.openingBalanceConfigured)) {
            return PeriodComparison(
                previousPeriodKey = prevKey,
                hasPreviousData = false,
                incomeDelta = 0L,
                incomeDeltaPercent = null,
                expenseDelta = 0L,
                expenseDeltaPercent = null,
                closingDelta = 0L,
            )
        }
        val incDelta = current.totalIncome - previous.totalIncome
        val expDelta = current.totalExpense - previous.totalExpense
        val incPct = if (previous.totalIncome > 0L) (incDelta.toDouble() * 100.0) / previous.totalIncome else null
        val expPct = if (previous.totalExpense > 0L) (expDelta.toDouble() * 100.0) / previous.totalExpense else null
        return PeriodComparison(
            previousPeriodKey = prevKey,
            hasPreviousData = true,
            incomeDelta = incDelta,
            incomeDeltaPercent = incPct,
            expenseDelta = expDelta,
            expenseDeltaPercent = expPct,
            closingDelta = current.closingBalance - previous.closingBalance,
        )
    }

    fun calculateBudgetStatuses(
        periodKey: String,
        budgets: List<BudgetEntity>,
        activeTransactions: List<TransactionEntity>,
    ): List<BudgetStatus> {
        val periodExpenses = activeTransactions.filter {
            it.deletedAt == null &&
                it.periodKey == periodKey &&
                it.transactionType == TransactionType.EXPENSE
        }
        return budgets
            .filter { it.period == periodKey && it.isActive }
            .map { budget ->
                val realized = if (budget.categoryId == null) {
                    periodExpenses.sumOf { it.amount }
                } else {
                    periodExpenses.filter {
                        it.categoryId == budget.categoryId ||
                            it.categoryNameSnapshot.equals(budget.categoryNameSnapshot, ignoreCase = true)
                    }.sumOf { it.amount }
                }
                val pct = if (budget.limitAmount > 0L) {
                    (realized.toDouble() * 100.0) / budget.limitAmount.toDouble()
                } else {
                    0.0
                }
                val remaining = (budget.limitAmount - realized).coerceAtLeast(0L)
                val over = (realized - budget.limitAmount).coerceAtLeast(0L)
                val level = when {
                    pct >= 100.0 -> BudgetAlertLevel.EXCEEDED_100
                    pct >= 80.0 -> BudgetAlertLevel.WARNING_80
                    else -> BudgetAlertLevel.NORMAL
                }
                BudgetStatus(
                    budget = budget,
                    realizedAmount = realized,
                    remainingAmount = remaining,
                    overBudgetAmount = over,
                    usagePercent = pct,
                    alertLevel = level,
                )
            }
            .sortedByDescending { it.usagePercent }
    }

    fun calculateAnalyticsBuckets(
        range: AnalyticsRange,
        periodKey: String,
        allActiveTransactions: List<TransactionEntity>,
    ): List<AnalyticsBucket> {
        val active = allActiveTransactions.filter { it.deletedAt == null }
        return when (range) {
            AnalyticsRange.DAILY -> {
                active.filter { it.periodKey == periodKey }
                    .groupBy { Formatters.formatIsoDate(it.dateMillis) }
                    .entries
                    .sortedBy { it.key }
                    .map { (iso, list) ->
                        AnalyticsBucket(
                            label = iso.takeLast(2),
                            income = list.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount },
                            expense = list.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount },
                        )
                    }
            }

            AnalyticsRange.WEEKLY -> {
                val periodTx = active.filter { it.periodKey == periodKey }
                if (periodTx.isEmpty()) return emptyList()
                (1..5).mapNotNull { weekIdx ->
                    val weekTx = periodTx.filter { tx ->
                        val cal = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
                        val day = cal.get(Calendar.DAY_OF_MONTH)
                        val bucket = ((day - 1) / 7) + 1
                        bucket == weekIdx
                    }
                    if (weekTx.isEmpty()) {
                        null
                    } else {
                        AnalyticsBucket(
                            label = "M$weekIdx",
                            income = weekTx.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount },
                            expense = weekTx.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount },
                        )
                    }
                }
            }

            AnalyticsRange.MONTHLY -> {
                val periods = active.map { it.periodKey }.distinct().sorted().takeLast(6)
                periods.map { p ->
                    val list = active.filter { it.periodKey == p }
                    AnalyticsBucket(
                        label = Formatters.formatShortPeriodLabel(p).take(3),
                        income = list.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount },
                        expense = list.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount },
                    )
                }
            }
        }
    }

    fun findPotentialDuplicates(
        type: TransactionType,
        amount: Long,
        dateMillis: Long,
        description: String,
        existingActive: List<TransactionEntity>,
        excludeId: String? = null,
    ): List<TransactionEntity> {
        val candidateDay = Formatters.formatIsoDate(dateMillis)
        val normalizedDesc = description.trim().lowercase()
        return existingActive.filter { tx ->
            if (tx.deletedAt != null || tx.id == excludeId) return@filter false
            if (tx.transactionType != type || tx.amount != amount) return@filter false
            val sameDay = Formatters.formatIsoDate(tx.dateMillis) == candidateDay
            val closeDate = abs(tx.dateMillis - dateMillis) <= 24L * 60L * 60L * 1000L
            val existingDesc = tx.description.trim().lowercase()
            val similarDesc = normalizedDesc.isNotEmpty() && (
                existingDesc == normalizedDesc ||
                    existingDesc.contains(normalizedDesc) ||
                    normalizedDesc.contains(existingDesc)
                )
            sameDay || (closeDate && similarDesc)
        }
    }

    private fun computeFingerprint(
        periodKey: String,
        openingBalance: Long,
        chronological: List<TransactionEntity>,
    ): String {
        val raw = buildString {
            append(periodKey).append('|').append(openingBalance).append('|')
            for (tx in chronological) {
                append(tx.id).append(':')
                    .append(tx.type).append(':')
                    .append(tx.amount).append(':')
                    .append(tx.categoryNameSnapshot).append(':')
                    .append(tx.dateMillis).append(':')
                    .append(tx.description).append(':')
                    .append(tx.updatedAt).append(';')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
