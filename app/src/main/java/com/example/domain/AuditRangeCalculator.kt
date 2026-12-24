package com.example.domain

import com.example.data.local.BudgetEntity
import com.example.data.local.DebtInstallmentEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

object AuditRangeCalculator {

    private const val MILLIS_PER_DAY = 86_400_000L
    private const val MICRO_EXPENSE_THRESHOLD_RP = 150_000L

    fun startOfLocalDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun endOfLocalDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    fun currentMonthRange(nowMillis: Long = System.currentTimeMillis()): AuditDateRange {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, startCal.getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val startMs = startOfLocalDay(startCal.timeInMillis)
        val endMs = endOfLocalDay(endCal.timeInMillis)
        val startIso = Formatters.formatIsoDate(startMs)
        val endIso = Formatters.formatIsoDate(endMs)
        val periodKey = Formatters.periodKey(year, month + 1)
        return AuditDateRange(
            preset = AuditDateRangePreset.CURRENT_MONTH,
            startMillis = startMs,
            endMillis = endMs,
            startDateIso = startIso,
            endDateIso = endIso,
            label = "Bulan Berjalan (${Formatters.formatPeriodLabel(periodKey)})",
            rangeKey = "CURRENT_MONTH:${startIso}_${endIso}",
        )
    }

    fun lastTwoMonthsRange(nowMillis: Long = System.currentTimeMillis()): AuditDateRange {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val endYear = cal.get(Calendar.YEAR)
        val endMonth = cal.get(Calendar.MONTH)
        val endCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, endYear)
            set(Calendar.MONTH, endMonth)
            set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, endYear)
            set(Calendar.MONTH, endMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
        }
        val startMs = startOfLocalDay(startCal.timeInMillis)
        val endMs = endOfLocalDay(endCal.timeInMillis)
        val startIso = Formatters.formatIsoDate(startMs)
        val endIso = Formatters.formatIsoDate(endMs)
        val startShort = Formatters.formatShortPeriodLabel(Formatters.periodKeyFromMillis(startMs))
        val endShort = Formatters.formatShortPeriodLabel(Formatters.periodKeyFromMillis(endMs))
        return AuditDateRange(
            preset = AuditDateRangePreset.LAST_2_MONTHS,
            startMillis = startMs,
            endMillis = endMs,
            startDateIso = startIso,
            endDateIso = endIso,
            label = "2 Bulan Terakhir ($startShort – $endShort)",
            rangeKey = "LAST_2_MONTHS:${startIso}_${endIso}",
        )
    }

    fun customRange(startLocalMillis: Long, endLocalMillis: Long): AuditDateRange {
        val rawStart = minOf(startLocalMillis, endLocalMillis)
        val rawEnd = maxOf(startLocalMillis, endLocalMillis)
        val startMs = startOfLocalDay(rawStart)
        val endMs = endOfLocalDay(rawEnd)
        val startIso = Formatters.formatIsoDate(startMs)
        val endIso = Formatters.formatIsoDate(endMs)
        return AuditDateRange(
            preset = AuditDateRangePreset.CUSTOM,
            startMillis = startMs,
            endMillis = endMs,
            startDateIso = startIso,
            endDateIso = endIso,
            label = "Custom (${Formatters.formatDate(startMs)} – ${Formatters.formatDate(endMs)})",
            rangeKey = "CUSTOM:${startIso}_${endIso}",
        )
    }

    fun buildSnapshot(
        range: AuditDateRange,
        allActiveTransactions: List<TransactionEntity>,
        allBudgets: List<BudgetEntity>,
        savingsGoals: List<SavingsGoalEntity>,
        debts: List<DebtReceivableEntity>,
        debtInstallments: List<DebtInstallmentEntity>,
    ): AuditRangeSnapshot {
        // 100% of active transactions within [startMillis, endMillis], sorted chronologically
        val matched = allActiveTransactions
            .filter { it.deletedAt == null && it.dateMillis in range.startMillis..range.endMillis }
            .sortedWith(
                compareBy<TransactionEntity> { it.dateMillis }
                    .thenBy { it.createdAt }
                    .thenBy { it.id },
            )

        var totalIncome = 0L
        var totalExpense = 0L
        var incomeCount = 0
        var expenseCount = 0
        var weekdayExpense = 0L
        var weekendExpense = 0L

        val dayBucketMap = linkedMapOf<String, Pair<Long, Long>>()
        val cal = Calendar.getInstance()

        for (tx in matched) {
            val safeAmount = tx.amount.coerceAtLeast(0L)
            val dayKey = Formatters.formatIsoDate(tx.dateMillis)
            val prevPair = dayBucketMap[dayKey] ?: (0L to 0L)
            if (tx.transactionType == TransactionType.INCOME) {
                totalIncome += safeAmount
                incomeCount++
                dayBucketMap[dayKey] = (prevPair.first + safeAmount) to prevPair.second
            } else {
                totalExpense += safeAmount
                expenseCount++
                dayBucketMap[dayKey] = prevPair.first to (prevPair.second + safeAmount)
                cal.timeInMillis = tx.dateMillis
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                    weekendExpense += safeAmount
                } else {
                    weekdayExpense += safeAmount
                }
            }
        }

        val netCashflow = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) {
            (netCashflow.toDouble() / totalIncome.toDouble()) * 100.0
        } else {
            null
        }

        val daySpan = max(1, (((range.endMillis - range.startMillis) + (MILLIS_PER_DAY / 2L)) / MILLIS_PER_DAY).toInt())
        val dailyPoints = dayBucketMap.entries.map { (dayKey, pair) ->
            DailyTotalPoint(
                label = dayKey.takeLast(5),
                dayKey = dayKey,
                income = pair.first,
                expense = pair.second,
            )
        }
        val activeExpenseDays = dailyPoints.count { it.expense > 0L }
        val avgDailyExpense = if (totalExpense > 0L && activeExpenseDays > 0) totalExpense / activeExpenseDays else 0L
        val peakExpenseDay = dailyPoints.filter { it.expense > 0L }.maxByOrNull { it.expense }
        val weekendShare = if (totalExpense > 0L) {
            (weekendExpense.toDouble() / totalExpense.toDouble()) * 100.0
        } else {
            0.0
        }

        val incomeBreakdown = buildCategoryBreakdown(
            transactions = matched.filter { it.transactionType == TransactionType.INCOME },
            type = TransactionType.INCOME,
            totalForType = totalIncome,
        )
        val expenseBreakdown = buildCategoryBreakdown(
            transactions = matched.filter { it.transactionType == TransactionType.EXPENSE },
            type = TransactionType.EXPENSE,
            totalForType = totalExpense,
        )

        // Previous comparison window of equal calendar-day duration immediately preceding range.startMillis (DST-safe)
        val prevEndCal = Calendar.getInstance().apply {
            timeInMillis = range.startMillis
            add(Calendar.DAY_OF_MONTH, -1)
        }
        val prevStartCal = Calendar.getInstance().apply {
            timeInMillis = prevEndCal.timeInMillis
            add(Calendar.DAY_OF_MONTH, -(daySpan - 1))
        }
        val prevEndMs = endOfLocalDay(prevEndCal.timeInMillis)
        val prevStartMs = startOfLocalDay(prevStartCal.timeInMillis)
        val prevLabel = "${Formatters.formatDate(prevStartMs)} – ${Formatters.formatDate(prevEndMs)}"
        val prevTransactions = allActiveTransactions.filter {
            it.deletedAt == null && it.dateMillis in prevStartMs..prevEndMs
        }
        val prevIncome = prevTransactions.filter { it.transactionType == TransactionType.INCOME }
            .sumOf { it.amount.coerceAtLeast(0L) }
        val prevExpense = prevTransactions.filter { it.transactionType == TransactionType.EXPENSE }
            .sumOf { it.amount.coerceAtLeast(0L) }
        val hasPrevData = prevTransactions.isNotEmpty()
        val incomeDeltaPct = if (hasPrevData && prevIncome > 0L) {
            ((totalIncome - prevIncome).toDouble() / prevIncome.toDouble()) * 100.0
        } else {
            null
        }
        val expenseDeltaPct = if (hasPrevData && prevExpense > 0L) {
            ((totalExpense - prevExpense).toDouble() / prevExpense.toDouble()) * 100.0
        } else {
            null
        }

        // Forensic local signals computed across 100% of expenses in range
        val expenseList = matched.filter { it.transactionType == TransactionType.EXPENSE }
        val microLeaks = detectMicroLeakClusters(expenseList)
        val outliers = detectOutlierExpenses(expenseList)
        val duplicateHints = detectDuplicateHints(matched)

        // Collect all overlapping YYYY-MM periods in range to gather matching Budgets
        val overlappingPeriods = collectOverlappingPeriodKeys(range.startMillis, range.endMillis)
        val rangeBudgets = overlappingPeriods.flatMap { pKey ->
            LedgerCalculator.calculateBudgetStatuses(
                periodKey = pKey,
                budgets = allBudgets,
                activeTransactions = allActiveTransactions,
            )
        }

        val debtPaidMap = debtInstallments.groupBy { it.debtId }
            .mapValues { (_, list) -> list.sumOf { it.amount.coerceAtLeast(0L) } }

        val fingerprint = computeRangeFingerprint(
            range = range,
            transactions = matched,
            budgets = rangeBudgets,
            savingsGoals = savingsGoals,
            debts = debts,
            debtPaidById = debtPaidMap,
        )

        return AuditRangeSnapshot(
            range = range,
            transactions = matched,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netCashflow = netCashflow,
            savingsRatePercent = savingsRate,
            incomeCount = incomeCount,
            expenseCount = expenseCount,
            daySpan = daySpan,
            activeExpenseDays = activeExpenseDays,
            averageDailyExpense = avgDailyExpense,
            weekdayExpense = weekdayExpense,
            weekendExpense = weekendExpense,
            weekendSharePercent = weekendShare,
            incomeBreakdown = incomeBreakdown,
            expenseBreakdown = expenseBreakdown,
            peakExpenseDay = peakExpenseDay,
            previousRangeLabel = prevLabel,
            hasPreviousData = hasPrevData,
            previousIncome = prevIncome,
            previousExpense = prevExpense,
            incomeDeltaPercent = incomeDeltaPct,
            expenseDeltaPercent = expenseDeltaPct,
            microLeakClusters = microLeaks,
            outlierExpenses = outliers,
            duplicateHints = duplicateHints,
            budgets = rangeBudgets,
            savingsGoals = savingsGoals,
            debts = debts,
            debtPaidById = debtPaidMap,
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
            .map { (name, items) ->
                val sum = items.sumOf { it.amount.coerceAtLeast(0L) }
                val pct = if (totalForType > 0L) (sum.toDouble() / totalForType.toDouble()) * 100.0 else 0.0
                CategoryBreakdown(
                    categoryName = name,
                    categoryId = items.firstOrNull()?.categoryId,
                    type = type,
                    totalAmount = sum,
                    transactionCount = items.size,
                    percentage = pct,
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    private fun detectMicroLeakClusters(expenses: List<TransactionEntity>): List<MicroLeakCluster> {
        val smallExpenses = expenses.filter { it.amount in 1L..MICRO_EXPENSE_THRESHOLD_RP }
        if (smallExpenses.isEmpty()) return emptyList()

        val byDesc = smallExpenses
            .groupBy { normalizeMerchantKey(it.description, it.categoryNameSnapshot) }
            .filter { (_, list) -> list.size >= 2 }
            .map { (_, list) ->
                val total = list.sumOf { it.amount.coerceAtLeast(0L) }
                MicroLeakCluster(
                    patternLabel = list.first().description.ifBlank { list.first().categoryNameSnapshot },
                    categoryName = list.first().categoryNameSnapshot,
                    count = list.size,
                    totalAmount = total,
                    averageAmount = total / list.size,
                )
            }

        val bySmallCategory = smallExpenses
            .groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
            .filter { (_, list) -> list.size >= 3 }
            .map { (cat, list) ->
                val total = list.sumOf { it.amount.coerceAtLeast(0L) }
                MicroLeakCluster(
                    patternLabel = "Transaksi kecil berulang ($cat)",
                    categoryName = cat,
                    count = list.size,
                    totalAmount = total,
                    averageAmount = total / list.size,
                )
            }

        return (byDesc + bySmallCategory)
            .distinctBy { "${it.categoryName}|${it.patternLabel.lowercase(Locale.ROOT)}" }
            .sortedByDescending { it.totalAmount }
            .take(12)
    }

    private fun normalizeMerchantKey(description: String, fallbackCategory: String): String {
        val cleaned = description
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val key = cleaned.split(" ").take(3).joinToString(" ")
        return key.ifBlank { fallbackCategory.lowercase(Locale.ROOT) }
    }

    private fun detectOutlierExpenses(expenses: List<TransactionEntity>): List<OutlierTransactionSignal> {
        if (expenses.size < 3) return emptyList()
        val amounts = expenses.map { it.amount.coerceAtLeast(0L).toDouble() }
        val mean = amounts.average()
        if (mean <= 0.0) return emptyList()
        val variance = amounts.map { (it - mean) * (it - mean) }.average()
        val stdDev = sqrt(variance)
        val threshold = max(mean * 2.2, mean + (1.5 * stdDev))

        return expenses
            .filter { it.amount.toDouble() >= threshold }
            .sortedByDescending { it.amount }
            .take(12)
            .map { tx ->
                OutlierTransactionSignal(
                    dateIso = Formatters.formatIsoDate(tx.dateMillis),
                    categoryName = tx.categoryNameSnapshot,
                    description = tx.description.ifBlank { tx.categoryNameSnapshot },
                    amount = tx.amount,
                    ratioToAverage = tx.amount.toDouble() / mean,
                )
            }
    }

    private fun detectDuplicateHints(transactions: List<TransactionEntity>): List<String> {
        val hints = mutableListOf<String>()
        val grouped = transactions.groupBy {
            "${Formatters.formatIsoDate(it.dateMillis)}|${it.type}|${it.amount}"
        }
        for ((_, list) in grouped) {
            if (list.size >= 2) {
                val first = list.first()
                val descs = list.joinToString(" & ") { "'${it.description}'" }
                hints.add(
                    "${Formatters.formatIsoDate(first.dateMillis)} (${list.size}x identik ${Formatters.formatRupiah(first.amount)}): $descs",
                )
            }
        }
        return hints.take(15)
    }

    private fun collectOverlappingPeriodKeys(startMillis: Long, endMillis: Long): List<String> {
        val result = mutableListOf<String>()
        val cal = Calendar.getInstance().apply {
            timeInMillis = startMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endKey = Formatters.periodKeyFromMillis(endMillis)
        var guard = 0
        while (guard < 60) {
            val key = Formatters.periodKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
            result.add(key)
            if (key >= endKey) break
            cal.add(Calendar.MONTH, 1)
            guard++
        }
        return result
    }

    private fun computeRangeFingerprint(
        range: AuditDateRange,
        transactions: List<TransactionEntity>,
        budgets: List<BudgetStatus>,
        savingsGoals: List<SavingsGoalEntity>,
        debts: List<DebtReceivableEntity>,
        debtPaidById: Map<String, Long>,
    ): String {
        val raw = buildString {
            append(range.rangeKey).append('|')
            append(transactions.size).append('|')
            for (tx in transactions) {
                append(tx.id).append(':')
                    .append(tx.type).append(':')
                    .append(tx.amount).append(':')
                    .append(tx.dateMillis).append(':')
                    .append(tx.updatedAt).append(';')
            }
            append("|B:")
            budgets.forEach {
                append(it.budget.id).append(':').append(it.budget.limitAmount).append(':').append(it.realizedAmount).append(';')
            }
            append("|S:")
            savingsGoals.forEach {
                append(it.id).append(':').append(it.currentAmount).append(':').append(it.targetAmount).append(';')
            }
            append("|D:")
            debts.forEach {
                append(it.id).append(':').append(it.principalAmount).append(':').append(debtPaidById[it.id] ?: 0L).append(':').append(it.isSettled).append(';')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(20)
    }

    fun formatMultiple(ratio: Double): String {
        return String.format(Locale.US, "%.1fx", abs(ratio))
    }
}
