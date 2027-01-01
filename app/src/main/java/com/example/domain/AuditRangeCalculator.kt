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
        val impulsiveBursts = detectImpulsiveBurstDays(expenseList, avgDailyExpense)
        val earlyHalfShare = calculateEarlyHalfExpenseShare(
            expenses = expenseList,
            startMillis = range.startMillis,
            endMillis = range.endMillis,
            totalExpense = totalExpense,
        )
        val categoryDeltas = buildCategoryPeriodDeltas(
            currentExpenseBreakdown = expenseBreakdown,
            previousTransactions = prevTransactions,
            hasPreviousData = hasPrevData,
        )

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
        val activeDebtIds = debts.filter { it.debtType == com.example.data.local.DebtType.DEBT }
            .map { it.id }
            .toSet()
        val debtPaidInRangeRp = debtInstallments
            .filter { it.debtId in activeDebtIds && it.paidDateMillis in range.startMillis..range.endMillis }
            .sumOf { it.amount.coerceAtLeast(0L) }

        val deterministicHealth = calculateDeterministicHealth(
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            savingsRatePercent = savingsRate,
            microLeaks = microLeaks,
            impulsiveBursts = impulsiveBursts,
            budgets = rangeBudgets,
            debts = debts,
            debtPaidById = debtPaidMap,
            debtPaidInRangeRp = debtPaidInRangeRp,
        )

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
            categoryDeltas = categoryDeltas,
            impulsiveBurstDays = impulsiveBursts,
            earlyHalfExpenseSharePercent = earlyHalfShare,
            debtPaidInRangeRp = debtPaidInRangeRp,
            deterministicHealth = deterministicHealth,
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

    private val SILENT_FEE_KEYWORDS = listOf(
        "admin", "biaya layanan", "ongkir", "parkir", "top up", "topup", "tarik tunai", "transfer", "materai",
    )

    /**
     * Builds mutually-exclusive (non-overlapping) verified leak clusters across 100% of small/silent expenses.
     * Every transaction ID is counted in at most ONE cluster so summing cluster totals NEVER double-counts Rupiah.
     */
    private fun detectMicroLeakClusters(expenses: List<TransactionEntity>): List<MicroLeakCluster> {
        val smallExpenses = expenses.filter { it.amount in 1L..MICRO_EXPENSE_THRESHOLD_RP }
        if (smallExpenses.isEmpty()) return emptyList()

        val claimedIds = hashSetOf<String>()
        val rawClusters = mutableListOf<MicroLeakCluster>()

        // 1. Silent fee / friction leak cluster (admin, ongkir, parkir, biaya layanan)
        val silentFeeTxs = smallExpenses.filter { tx ->
            val hay = "${tx.description} ${tx.notes}".lowercase(Locale.ROOT)
            SILENT_FEE_KEYWORDS.any { kw -> hay.contains(kw) }
        }
        if (silentFeeTxs.size >= 2) {
            claimedIds.addAll(silentFeeTxs.map { it.id })
            val total = silentFeeTxs.sumOf { it.amount.coerceAtLeast(0L) }
            val topCat = silentFeeTxs.groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
                .maxByOrNull { it.value.size }?.key ?: "Lainnya"
            rawClusters.add(
                MicroLeakCluster(
                    patternLabel = "Biaya Admin, Ongkir & Parkir Kecil",
                    categoryName = topCat,
                    count = silentFeeTxs.size,
                    totalAmount = total,
                    averageAmount = total / silentFeeTxs.size,
                    isSilentFee = true,
                ),
            )
        }

        // 2. Specific merchant / repeated description clusters (only from unclaimed small expenses)
        val byDesc = smallExpenses
            .filter { it.id !in claimedIds }
            .groupBy { normalizeMerchantKey(it.description, it.categoryNameSnapshot) }
            .filter { (_, list) -> list.size >= 2 }
            .entries
            .sortedByDescending { (_, list) -> list.sumOf { it.amount.coerceAtLeast(0L) } }

        for ((_, list) in byDesc) {
            claimedIds.addAll(list.map { it.id })
            val total = list.sumOf { it.amount.coerceAtLeast(0L) }
            val first = list.first()
            rawClusters.add(
                MicroLeakCluster(
                    patternLabel = first.description.ifBlank { first.categoryNameSnapshot },
                    categoryName = first.categoryNameSnapshot.ifBlank { "Lainnya" },
                    count = list.size,
                    totalAmount = total,
                    averageAmount = total / list.size,
                ),
            )
        }

        // 3. Remaining scattered micro-expenses grouped by category (3+ unclaimed small expenses)
        val byRemainingCategory = smallExpenses
            .filter { it.id !in claimedIds }
            .groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
            .filter { (_, list) -> list.size >= 3 }

        for ((cat, list) in byRemainingCategory) {
            claimedIds.addAll(list.map { it.id })
            val total = list.sumOf { it.amount.coerceAtLeast(0L) }
            rawClusters.add(
                MicroLeakCluster(
                    patternLabel = "Pengeluaran kecil tersebar ($cat)",
                    categoryName = cat,
                    count = list.size,
                    totalAmount = total,
                    averageAmount = total / list.size,
                ),
            )
        }

        return rawClusters
            .sortedByDescending { it.totalAmount }
            .take(8)
            .mapIndexed { idx, cluster ->
                cluster.copy(id = "LEAK_${idx + 1}")
            }
    }

    private fun detectImpulsiveBurstDays(
        expenses: List<TransactionEntity>,
        averageDailyExpense: Long,
    ): List<ImpulsiveBurstDaySignal> {
        if (expenses.size < 3) return emptyList()
        val byDay = expenses.groupBy { Formatters.formatIsoDate(it.dateMillis) }
        return byDay.entries
            .mapNotNull { (dayIso, dayTxs) ->
                if (dayTxs.size < 3) return@mapNotNull null
                val dayTotal = dayTxs.sumOf { it.amount.coerceAtLeast(0L) }
                val ratio = if (averageDailyExpense > 0L) {
                    dayTotal.toDouble() / averageDailyExpense.toDouble()
                } else {
                    1.0
                }
                // Flag days with >= 4 transactions OR (>= 3 transactions AND >= 1.35x average daily spend)
                if (dayTxs.size >= 4 || ratio >= 1.35) {
                    val topCats = dayTxs
                        .groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
                        .entries
                        .sortedByDescending { (_, l) -> l.sumOf { it.amount.coerceAtLeast(0L) } }
                        .take(2)
                        .joinToString(", ") { it.key }
                    ImpulsiveBurstDaySignal(
                        dateIso = dayIso,
                        transactionCount = dayTxs.size,
                        totalAmount = dayTotal,
                        topCategories = topCats,
                        ratioToDailyAverage = ratio,
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareByDescending<ImpulsiveBurstDaySignal> { it.transactionCount }
                    .thenByDescending { it.totalAmount },
            )
            .take(6)
    }

    private fun calculateEarlyHalfExpenseShare(
        expenses: List<TransactionEntity>,
        startMillis: Long,
        endMillis: Long,
        totalExpense: Long,
    ): Double {
        if (expenses.isEmpty() || totalExpense <= 0L || endMillis <= startMillis) return 0.0
        val midMillis = startMillis + ((endMillis - startMillis) / 2L)
        val earlySum = expenses.filter { it.dateMillis <= midMillis }
            .sumOf { it.amount.coerceAtLeast(0L) }
        return (earlySum.toDouble() / totalExpense.toDouble()) * 100.0
    }

    private fun buildCategoryPeriodDeltas(
        currentExpenseBreakdown: List<CategoryBreakdown>,
        previousTransactions: List<TransactionEntity>,
        hasPreviousData: Boolean,
    ): List<CategoryPeriodDelta> {
        if (!hasPreviousData) return emptyList()
        val prevExpenseByCat = previousTransactions
            .filter { it.transactionType == TransactionType.EXPENSE }
            .groupBy { it.categoryNameSnapshot.ifBlank { "Lainnya" } }
            .mapValues { (_, list) -> list.sumOf { it.amount.coerceAtLeast(0L) } }

        val allCats = (currentExpenseBreakdown.map { it.categoryName } + prevExpenseByCat.keys).distinct()
        val currMap = currentExpenseBreakdown.associateBy { it.categoryName }

        return allCats.mapNotNull { cat ->
            val curr = currMap[cat]
            val currAmt = curr?.totalAmount ?: 0L
            val currCount = curr?.transactionCount ?: 0
            val prevAmt = prevExpenseByCat[cat] ?: 0L
            if (currAmt == 0L && prevAmt == 0L) return@mapNotNull null
            val delta = currAmt - prevAmt
            val deltaPct = if (prevAmt > 0L) {
                (delta.toDouble() / prevAmt.toDouble()) * 100.0
            } else {
                null
            }
            CategoryPeriodDelta(
                categoryName = cat,
                currentAmount = currAmt,
                currentCount = currCount,
                previousAmount = prevAmt,
                deltaAmount = delta,
                deltaPercent = deltaPct,
            )
        }
            .sortedByDescending { abs(it.deltaAmount) }
            .take(8)
    }

    /**
     * 100% Deterministic Financial Health Scoring in Kotlin (zero LLM guesswork).
     * Pillars (0..100):
     * 1. Cashflow & Savings Rate: 0..40 pts
     * 2. Leak & Impulse Control: 0..25 pts
     * 3. Budget Discipline: 0..20 pts
     * 4. Debt Burden / Obligation Control: 0..15 pts
     */
    internal fun calculateDeterministicHealth(
        totalIncome: Long,
        totalExpense: Long,
        savingsRatePercent: Double?,
        microLeaks: List<MicroLeakCluster>,
        impulsiveBursts: List<ImpulsiveBurstDaySignal>,
        budgets: List<BudgetStatus>,
        debts: List<DebtReceivableEntity>,
        debtPaidById: Map<String, Long>,
        debtPaidInRangeRp: Long,
    ): DeterministicHealthAssessment {
        val verifiedLeakTotal = microLeaks.sumOf { it.totalAmount.coerceAtLeast(0L) }
            .coerceAtMost(totalExpense)
        val leakSharePct = if (totalExpense > 0L) {
            (verifiedLeakTotal.toDouble() / totalExpense.toDouble()) * 100.0
        } else {
            0.0
        }
        val expenseToIncomePct = if (totalIncome > 0L) {
            (totalExpense.toDouble() / totalIncome.toDouble()) * 100.0
        } else {
            null
        }
        val dsrPct = if (totalIncome > 0L && debtPaidInRangeRp > 0L) {
            (debtPaidInRangeRp.toDouble() / totalIncome.toDouble()) * 100.0
        } else {
            null
        }

        // Pillar 1: Cashflow & Savings Rate (max 40)
        val cashflowPts = when {
            totalIncome <= 0L && totalExpense <= 0L -> 25
            totalIncome <= 0L && totalExpense > 0L -> 12
            else -> {
                val sr = savingsRatePercent ?: 0.0
                when {
                    sr >= 30.0 -> 40
                    sr >= 20.0 -> 35
                    sr >= 10.0 -> 28
                    sr >= 0.0 -> 20
                    sr >= -15.0 -> 10
                    else -> 3
                }
            }
        }

        // Pillar 2: Leak & Impulse Control (max 25)
        val baseLeakPts = when {
            totalExpense <= 0L -> 25
            leakSharePct <= 5.0 -> 25
            leakSharePct <= 12.0 -> 20
            leakSharePct <= 20.0 -> 14
            leakSharePct <= 30.0 -> 9
            else -> 5
        }
        val impulsePenalty = (impulsiveBursts.size * 2).coerceAtMost(6)
        val leakPts = (baseLeakPts - impulsePenalty).coerceAtLeast(2)

        val leakRiskLevel = when {
            totalExpense <= 0L -> LeakRiskLevel.LOW
            leakSharePct >= 18.0 || impulsiveBursts.size >= 4 -> LeakRiskLevel.HIGH
            leakSharePct >= 8.0 || verifiedLeakTotal >= 250_000L || impulsiveBursts.size >= 2 -> LeakRiskLevel.MEDIUM
            else -> LeakRiskLevel.LOW
        }

        // Pillar 3: Budget Discipline (max 20)
        val budgetPts = if (budgets.isEmpty()) {
            // Neutral baseline when user hasn't configured budgets yet
            14
        } else {
            val exceeded = budgets.count { it.alertLevel == BudgetAlertLevel.EXCEEDED_100 }
            val warning = budgets.count { it.alertLevel == BudgetAlertLevel.WARNING_80 }
            when {
                exceeded == 0 && warning == 0 -> 20
                exceeded == 0 -> (18 - (warning * 2)).coerceAtLeast(12)
                else -> (12 - (exceeded * 4)).coerceAtLeast(3)
            }
        }

        // Pillar 4: Debt Control (max 15)
        val activeDebts = debts.filter {
            it.debtType == com.example.data.local.DebtType.DEBT && !it.isSettled
        }
        val remainingActiveDebtRp = activeDebts.sumOf { d ->
            (d.principalAmount - (debtPaidById[d.id] ?: 0L)).coerceAtLeast(0L)
        }
        val nowMs = System.currentTimeMillis()
        val overdueDebtCount = activeDebts.count { d ->
            val rem = (d.principalAmount - (debtPaidById[d.id] ?: 0L)).coerceAtLeast(0L)
            rem > 0L && d.dueDateMillis != null && d.dueDateMillis < nowMs
        }
        val debtPts = when {
            remainingActiveDebtRp <= 0L -> 15
            overdueDebtCount > 0 -> 5
            dsrPct != null && dsrPct > 35.0 -> 6
            totalIncome > 0L && remainingActiveDebtRp > totalIncome -> 8
            else -> 12
        }

        val totalScore = (cashflowPts + leakPts + budgetPts + debtPts).coerceIn(0, 100)
        val grade = gradeForHealthScore(totalScore)

        // Realistic savings cap derived strictly from actual verified leaks & over-budget amounts
        val overBudgetTotal = budgets.sumOf { it.overBudgetAmount.coerceAtLeast(0L) }
        val realisticFromLeaks = (verifiedLeakTotal * 60L) / 100L // 60% of micro-leaks is realistically cuttable
        val realisticFromOverBudget = (overBudgetTotal * 75L) / 100L
        val baselineFlex = (totalExpense * 15L) / 100L
        val recommendedPotential = maxOf(realisticFromLeaks, realisticFromOverBudget)
            .let { if (it > 0L) it else (totalExpense * 8L) / 100L }
            .coerceAtMost((totalExpense * 35L) / 100L)
        val hardCap = maxOf(verifiedLeakTotal, overBudgetTotal, baselineFlex)
            .coerceAtMost((totalExpense * 40L) / 100L)

        val pillarSummary = "Skor $totalScore/100 ($grade) = Arus Kas $cashflowPts/40 + Kontrol Kebocoran/Impulsif $leakPts/25 + Disiplin Anggaran $budgetPts/20 + Beban Utang $debtPts/15"

        return DeterministicHealthAssessment(
            healthScore = totalScore,
            healthGrade = grade,
            leakRiskLevel = leakRiskLevel,
            verifiedLeakTotalRp = verifiedLeakTotal,
            verifiedLeakSharePercent = leakSharePct,
            expenseToIncomePercent = expenseToIncomePct,
            debtServiceRatioPercent = dsrPct,
            maxRealisticSavingsCapRp = hardCap,
            recommendedSavingsPotentialRp = recommendedPotential,
            pillarSummary = pillarSummary,
        )
    }

    fun gradeForHealthScore(score: Int): String = when {
        score >= 85 -> "Sangat Sehat"
        score >= 70 -> "Sehat"
        score >= 55 -> "Stabil"
        score >= 40 -> "Perlu Perhatian"
        else -> "Kritis"
    }

    private val MERCHANT_NOISE_WORDS = setOf(
        "pagi", "siang", "sore", "malam", "tadi", "lagi", "harian", "mingguan", "beli", "bayar", "di", "ke",
    )

    private fun normalizeMerchantKey(description: String, fallbackCategory: String): String {
        val cleaned = description
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val tokens = cleaned.split(" ")
            .filter { it.isNotBlank() && it !in MERCHANT_NOISE_WORDS }
        val key = tokens.take(2).joinToString(" ")
        return key.ifBlank {
            cleaned.split(" ").take(2).joinToString(" ").ifBlank { fallbackCategory.lowercase(Locale.ROOT) }
        }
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
