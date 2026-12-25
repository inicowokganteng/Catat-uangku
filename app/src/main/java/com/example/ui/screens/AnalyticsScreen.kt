package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.DebtType
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionType
import com.example.domain.AnalyticsRange
import com.example.domain.AuditDateRangePreset
import com.example.domain.BudgetAlertLevel
import com.example.domain.Formatters
import com.example.domain.LedgerCalculator
import com.example.ui.components.CashflowBarChart
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PeriodSelectorBar
import com.example.ui.components.RupiahOutlinedTextField
import com.example.ui.components.SemanticBadge
import com.example.ui.components.SpendingTrendLineChart
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.AiAuditUiState
import com.example.ui.viewmodel.CatatUangkuUiState

@Composable
fun AnalyticsScreen(
    uiState: CatatUangkuUiState,
    aiAuditState: AiAuditUiState,
    auditFollowUpText: String?,
    auditFollowUpLoading: Boolean,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onSelectAuditRangePreset: (AuditDateRangePreset) -> Unit,
    onSetAuditCustomDateRange: (Long, Long) -> Unit,
    onRunFinancialAudit: () -> Unit,
    onRunFinancialAuditFast: () -> Unit,
    onRefreshAiSessionAndRetryAudit: () -> Unit = onRunFinancialAudit,
    onCancelFinancialAudit: () -> Unit,
    onSelectSavedAuditReport: (String) -> Unit,
    onDeleteSavedAuditReport: (String) -> Unit,
    onAskAuditFollowUp: (String) -> Unit,
    onSaveBudget: (String?, String, Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onSaveSavingsGoal: (SavingsGoalEntity) -> Unit,
    onContributeSavingsGoal: (SavingsGoalEntity, Long) -> Unit,
    onDeleteSavingsGoal: (String) -> Unit,
    onAddDebt: (DebtType, String, Long, Long?, String) -> Unit,
    onRecordDebtInstallment: (DebtReceivableEntity, Long, Long, String) -> Unit,
    onDeleteDebt: (String) -> Unit,
    onSaveRecurring: (RecurringTransactionEntity) -> Unit,
    onConfirmRecurring: (RecurringTransactionEntity) -> Unit,
    onSkipRecurring: (RecurringTransactionEntity) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("Grafik", "AI Auditor", "Anggaran", "Alat Keuangan")

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedSubTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            subTabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    text = { Text(title, fontWeight = if (selectedSubTab == idx) FontWeight.Bold else FontWeight.Medium) },
                    modifier = Modifier.testTag("analytics_subtab_$idx"),
                )
            }
        }

        when (selectedSubTab) {
            0 -> AnalyticsChartsTab(
                uiState = uiState,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod,
                onSelectPeriod = onSelectPeriod,
            )

            1 -> AiAuditorTab(
                uiState = uiState,
                aiAuditState = aiAuditState,
                followUpText = auditFollowUpText,
                followUpLoading = auditFollowUpLoading,
                onSelectRangePreset = onSelectAuditRangePreset,
                onSetCustomDateRange = onSetAuditCustomDateRange,
                onRunAudit = onRunFinancialAudit,
                onRunAuditFast = onRunFinancialAuditFast,
                onRefreshAndRetryAudit = onRefreshAiSessionAndRetryAudit,
                onCancelAudit = onCancelFinancialAudit,
                onSelectSavedReport = onSelectSavedAuditReport,
                onDeleteSavedReport = onDeleteSavedAuditReport,
                onAskFollowUp = onAskAuditFollowUp,
            )

            2 -> BudgetingTab(
                uiState = uiState,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod,
                onSelectPeriod = onSelectPeriod,
                onSaveBudget = onSaveBudget,
                onDeleteBudget = onDeleteBudget,
            )

            else -> FinanceToolsPanel(
                uiState = uiState,
                onSaveSavingsGoal = onSaveSavingsGoal,
                onContributeSavingsGoal = onContributeSavingsGoal,
                onDeleteSavingsGoal = onDeleteSavingsGoal,
                onAddDebt = onAddDebt,
                onRecordDebtInstallment = onRecordDebtInstallment,
                onDeleteDebt = onDeleteDebt,
                onSaveRecurring = onSaveRecurring,
                onConfirmRecurring = onConfirmRecurring,
                onSkipRecurring = onSkipRecurring,
                onDeleteRecurring = onDeleteRecurring,
            )
        }
    }
}

@Composable
private fun AnalyticsChartsTab(
    uiState: CatatUangkuUiState,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectPeriod: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    val summary = uiState.periodSummary
    val comparison = uiState.periodComparison
    var selectedRange by rememberSaveable { mutableStateOf(AnalyticsRange.DAILY) }

    val buckets = remember(selectedRange, uiState.selectedPeriodKey, uiState.activeTransactions) {
        LedgerCalculator.calculateAnalyticsBuckets(
            range = selectedRange,
            periodKey = uiState.selectedPeriodKey,
            allActiveTransactions = uiState.activeTransactions,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            PeriodSelectorBar(
                periodKey = uiState.selectedPeriodKey,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod,
                onJumpCurrent = { onSelectPeriod(Formatters.currentPeriodKey()) },
            )
        }

        // Range filter: Harian / Mingguan / Bulanan (PRD 7.1)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(range.label) },
                        modifier = Modifier.testTag("analytics_range_${range.name}"),
                    )
                }
            }
        }

        // Core metrics card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Ringkasan Inti Periode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Rata-rata Keluar/Hari Aktif", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatRupiah(summary.averageDailyExpense), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Hari Pengeluaran Tertinggi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = summary.peakExpenseDay?.let { "${it.dayKey} (${Formatters.formatRupiah(it.expense, compact = true)})" } ?: "Belum ada",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    HorizontalDivider()

                    // Period Comparison (PRD 7.2 & 7.4)
                    Text(
                        text = "Perbandingan dengan ${Formatters.formatPeriodLabel(comparison.previousPeriodKey)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (!comparison.hasPreviousData) {
                        Text(
                            text = "Data periode sebelumnya belum tersedia. Catat transaksi minimal 2 bulan berbeda untuk melihat perbandingan antarperiode dan proyeksi tren.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Perubahan Pemasukan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${if (comparison.incomeDelta >= 0) "+" else ""}${Formatters.formatRupiah(comparison.incomeDelta)}" +
                                        (comparison.incomeDeltaPercent?.let { " (${Formatters.formatPercent(it)})" } ?: ""),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (comparison.incomeDelta >= 0) semantic.income else semantic.expense,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Perubahan Pengeluaran", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${if (comparison.expenseDelta >= 0) "+" else ""}${Formatters.formatRupiah(comparison.expenseDelta)}" +
                                        (comparison.expenseDeltaPercent?.let { " (${Formatters.formatPercent(it)})" } ?: ""),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (comparison.expenseDelta <= 0) semantic.income else semantic.expense,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bar Chart: Income vs Expense
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Perbandingan Pemasukan & Pengeluaran (${selectedRange.label})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    CashflowBarChart(
                        buckets = buckets,
                        periodSubtitle = Formatters.formatPeriodLabel(uiState.selectedPeriodKey),
                    )
                }
            }
        }

        // Line Chart: Spending Trend
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Tren Pengeluaran (${selectedRange.label})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    SpendingTrendLineChart(buckets = buckets)
                }
            }
        }

        // Donut Charts: Category Composition
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Komposisi Kategori Pengeluaran",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    CategoryDonutChart(
                        items = summary.expenseBreakdown,
                        totalAmount = summary.totalExpense,
                        centerLabel = "Keluar",
                    )

                    HorizontalDivider()

                    Text(
                        text = "Komposisi Kategori Pemasukan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    CategoryDonutChart(
                        items = summary.incomeBreakdown,
                        totalAmount = summary.totalIncome,
                        centerLabel = "Masuk",
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun BudgetingTab(
    uiState: CatatUangkuUiState,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onSaveBudget: (String?, String, Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteBudget by remember { mutableStateOf<com.example.domain.BudgetStatus?>(null) }

    pendingDeleteBudget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteBudget = null },
            title = { Text("Hapus Anggaran?") },
            text = { Text("Anggaran '${target.budget.categoryNameSnapshot}' (${Formatters.formatRupiah(target.budget.limitAmount)}) untuk ${Formatters.formatPeriodLabel(target.budget.period)} akan dihapus.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBudget(target.budget.id)
                        pendingDeleteBudget = null
                    },
                ) { Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteBudget = null }) { Text("Batal") }
            },
        )
    }

    val expenseCategories = remember(uiState.categories) {
        uiState.categories.filter { it.isActive && it.transactionType == TransactionType.EXPENSE }
    }

    if (showAddDialog) {
        AddBudgetDialog(
            periodKey = uiState.selectedPeriodKey,
            expenseCategories = expenseCategories,
            onDismiss = { showAddDialog = false },
            onSave = { catId, catName, limit ->
                onSaveBudget(catId, catName, limit)
                showAddDialog = false
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PeriodSelectorBar(
                periodKey = uiState.selectedPeriodKey,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod,
                onJumpCurrent = { onSelectPeriod(Formatters.currentPeriodKey()) },
            )
        }

        item {
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_budget_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tambah Anggaran ${Formatters.formatPeriodLabel(uiState.selectedPeriodKey)}")
            }
        }

        if (uiState.budgetStatuses.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Info,
                    title = "Belum ada anggaran diatur",
                    description = "Tetapkan batas pengeluaran bulanan total atau per kategori. Aplikasi otomatis memberi peringatan pada 80% dan 100% realisasi.",
                )
            }
        } else {
            items(uiState.budgetStatuses, key = { it.budget.id }) { status ->
                val barColor = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED_100 -> semantic.expense
                    BudgetAlertLevel.WARNING_80 -> semantic.warning
                    BudgetAlertLevel.NORMAL -> semantic.income
                }
                val badgeBg = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED_100 -> semantic.expenseContainer
                    BudgetAlertLevel.WARNING_80 -> semantic.warningContainer
                    BudgetAlertLevel.NORMAL -> semantic.incomeContainer
                }
                val badgeFg = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED_100 -> semantic.onExpenseContainer
                    BudgetAlertLevel.WARNING_80 -> semantic.onWarningContainer
                    BudgetAlertLevel.NORMAL -> semantic.onIncomeContainer
                }
                val badgeLabel = when (status.alertLevel) {
                    BudgetAlertLevel.EXCEEDED_100 -> "Melewati Batas (≥100%)"
                    BudgetAlertLevel.WARNING_80 -> "Peringatan ≥80%"
                    BudgetAlertLevel.NORMAL -> "Aman"
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = status.budget.categoryNameSnapshot,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Periode ${Formatters.formatPeriodLabel(status.budget.period)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SemanticBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)
                            IconButton(onClick = { pendingDeleteBudget = status }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus anggaran")
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (status.usagePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Terpakai: ${Formatters.formatRupiah(status.realizedAmount)} (${Formatters.formatPercent(status.usagePercent)})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Batas: ${Formatters.formatRupiah(status.budget.limitAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (status.overBudgetAmount > 0L) {
                            Text(
                                text = "Peringatan: Anggaran ${status.budget.categoryNameSnapshot} terlampaui sebesar ${Formatters.formatRupiah(status.overBudgetAmount)}.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.expense,
                            )
                        } else {
                            Text(
                                text = "Sisa anggaran: ${Formatters.formatRupiah(status.remainingAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddBudgetDialog(
    periodKey: String,
    expenseCategories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (String?, String, Long) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf<CategoryEntity?>(null) } // null = Total Bulanan
    var limitText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Anggaran Bulanan", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Periode: ${Formatters.formatPeriodLabel(periodKey)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Total Bulanan") },
                    )
                    expenseCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory?.id == cat.id,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.name) },
                        )
                    }
                }
                RupiahOutlinedTextField(
                    digitsValue = limitText,
                    onDigitsChange = {
                        limitText = it
                        error = null
                    },
                    label = "Nominal Batas (Rupiah)",
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = Formatters.parseRupiahDigits(limitText) ?: 0L
                    if (amount <= 0L) {
                        error = "Nominal batas harus lebih besar dari Rp0."
                        return@Button
                    }
                    onSave(
                        selectedCategory?.id,
                        selectedCategory?.name ?: "Total Pengeluaran Bulanan",
                        amount,
                    )
                },
            ) {
                Text("Simpan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
