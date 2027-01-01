package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.AnalyticsRange
import com.example.domain.BudgetAlertLevel
import com.example.domain.Formatters
import com.example.domain.LedgerCalculator
import com.example.ui.components.CashflowBarChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PeriodSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SemanticBadge
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.CatatTheme
import com.example.ui.theme.VisualStyle
import com.example.ui.viewmodel.CatatUangkuUiState

@Composable
fun DashboardScreen(
    uiState: CatatUangkuUiState,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onOpenOpeningBalance: () -> Unit,
    onAcceptCarryForward: (Long) -> Unit,
    onQuickAddTransaction: (TransactionType) -> Unit,
    onOpenSmartInput: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onSelectTransaction: (TransactionEntity) -> Unit,
    onCycleVisualStyle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = CatatTheme.semantic
    val summary = uiState.periodSummary
    val prefs = uiState.userPreferences
    val compactRp = prefs.compactRupiah
    val visualStyle = prefs.visualStyle
    val isCozy = visualStyle == VisualStyle.COZY_KAWAII
    var historyExpanded by rememberSaveable { mutableStateOf(false) }

    val dailyBuckets = remember(uiState.selectedPeriodKey, uiState.activeTransactions) {
        LedgerCalculator.calculateAnalyticsBuckets(
            range = AnalyticsRange.DAILY,
            periodKey = uiState.selectedPeriodKey,
            allActiveTransactions = uiState.activeTransactions,
        )
    }

    val recentTransactions = remember(summary) {
        summary.runningItemsChronological.reversed().take(5)
    }

    val alertBudgets = remember(uiState.budgetStatuses) {
        uiState.budgetStatuses.filter { it.alertLevel != BudgetAlertLevel.NORMAL }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Personal Greeting, Avatar & 1-Tap Visual Style Switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigateToProfile() }
                        .padding(vertical = 4.dp),
                ) {
                    UserAvatarBadge(
                        avatarKey = prefs.avatarKey,
                        customAvatarPath = prefs.customAvatarPath,
                        size = 48.dp,
                        contentDescription = "Avatar profil ${prefs.displayName}",
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Halo, ${prefs.displayName}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("dashboard_greeting"),
                        )
                        Text(
                            text = if (isCozy) {
                                "Yuk catat keuanganmu dengan santai."
                            } else {
                                "Catat setiap rupiah. Pahami keputusan."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onCycleVisualStyle,
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("dashboard_style_switcher"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = "Ganti gaya tampilan dashboard",
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = visualStyle.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 2. Period Selector
        item {
            PeriodSelectorBar(
                periodKey = uiState.selectedPeriodKey,
                onPrevious = onPreviousPeriod,
                onNext = onNextPeriod,
                onJumpCurrent = { onSelectPeriod(Formatters.currentPeriodKey()) },
            )
        }

        // 3. Carry-Forward Suggestion Banner (PRD 5.3 — optional, never forced)
        uiState.carryForwardSuggestion?.let { recommendedAmount ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = semantic.infoContainer),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = semantic.onInfoContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Rekomendasi Saldo Awal",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onInfoContainer,
                            )
                        }
                        Text(
                            text = "Saldo akhir bulan sebelumnya adalah ${Formatters.formatRupiah(recommendedAmount)}. Ingin menjadikannya saldo awal ${Formatters.formatPeriodLabel(uiState.selectedPeriodKey)}?",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onInfoContainer,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAcceptCarryForward(recommendedAmount) },
                                modifier = Modifier.testTag("accept_carry_forward_button"),
                            ) {
                                Text("Gunakan Rekomendasi")
                            }
                            OutlinedButton(onClick = onOpenOpeningBalance) {
                                Text("Atur Manual")
                            }
                        }
                    }
                }
            }
        }

        // 4. Hero Balance Card with Transparency Label & Switchable Style (PRD 3.2 & 5.4)
        item {
            val heroShape = RoundedCornerShape(if (isCozy) 28.dp else 24.dp)
            val mascotRes = when (visualStyle) {
                VisualStyle.EXECUTIVE_NAVY -> R.drawable.img_mascot_executive_male
                VisualStyle.CARBON_PRO -> R.drawable.img_mascot_carbon_pro
                VisualStyle.CLASSIC -> null
                VisualStyle.FINTECH_ANIME -> R.drawable.img_mascot_fintech_anime_1798116835595
                VisualStyle.COZY_KAWAII -> R.drawable.img_mascot_cozy_kawaii_1798116836778
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(semantic.heroStart, semantic.heroEnd),
                        ),
                    )
                    .then(
                        if (isCozy) {
                            Modifier.border(
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                heroShape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Saldo Akumulasi",
                                style = MaterialTheme.typography.labelLarge,
                                color = semantic.heroSubtleTextColor,
                            )
                            Text(
                                text = Formatters.formatRupiah(summary.closingBalance, compact = compactRp),
                                style = if (mascotRes != null) {
                                    MaterialTheme.typography.headlineMedium
                                } else {
                                    MaterialTheme.typography.displaySmall
                                },
                                color = semantic.heroTextColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("dashboard_closing_balance"),
                            )
                            Surface(
                                color = semantic.heroChipBg,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = if (summary.netCashflow >= 0L) {
                                        "Arus kas bulan ini +${Formatters.formatRupiah(summary.netCashflow, compact = compactRp)}"
                                    } else {
                                        "Arus kas bulan ini ${Formatters.formatRupiah(summary.netCashflow, compact = compactRp)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.heroTextColor,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (mascotRes != null) {
                            Spacer(Modifier.width(12.dp))
                            val mascotShape = RoundedCornerShape(if (isCozy) 24.dp else 20.dp)
                            val previewPainter = if (LocalInspectionMode.current) {
                                painterResource(mascotRes)
                            } else {
                                null
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (isCozy) 88.dp else 84.dp)
                                    .clip(mascotShape)
                                    .background(semantic.heroChipBg)
                                    .border(
                                        BorderStroke(1.5.dp, semantic.heroTextColor.copy(alpha = 0.25f)),
                                        mascotShape,
                                    ),
                            ) {
                                AsyncImage(
                                    model = mascotRes,
                                    contentDescription = if (isCozy) {
                                        "Maskot Cozy Kawaii Catat Uangku"
                                    } else {
                                        "Maskot Modern Fintech Anime Catat Uangku"
                                    },
                                    placeholder = previewPainter,
                                    error = previewPainter,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = semantic.heroTextColor.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saldo Awal (${summary.openingBalanceSource.labelId})",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroSubtleTextColor,
                            )
                            Text(
                                text = Formatters.formatRupiah(summary.openingBalance, compact = compactRp),
                                style = MaterialTheme.typography.titleMedium,
                                color = semantic.heroTextColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("dashboard_opening_balance"),
                            )
                        }
                        IconButton(
                            onClick = onOpenOpeningBalance,
                            modifier = Modifier.testTag("edit_opening_balance_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Atur saldo awal",
                                tint = semantic.heroTextColor,
                            )
                        }
                    }

                    Surface(
                        color = semantic.heroChipBg,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = semantic.heroTextColor.copy(alpha = 0.88f),
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Saldo pencatatan pribadi berdasarkan transaksi Anda, bukan saldo bank terverifikasi.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroTextColor.copy(alpha = 0.90f),
                            )
                        }
                    }
                }
            }
        }

        // 5. Semantic Income & Expense Summary Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = semantic.incomeContainer),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ArrowDownward,
                                contentDescription = "Pemasukan",
                                tint = semantic.income,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Pemasukan",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.onIncomeContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = Formatters.formatRupiah(summary.totalIncome, compact = compactRp),
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.onIncomeContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("dashboard_total_income"),
                        )
                        Text(
                            text = "${summary.incomeCount} transaksi",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.onIncomeContainer.copy(alpha = 0.78f),
                        )
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = semantic.expenseContainer),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ArrowUpward,
                                contentDescription = "Pengeluaran",
                                tint = semantic.expense,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Pengeluaran",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.onExpenseContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = Formatters.formatRupiah(summary.totalExpense, compact = compactRp),
                            style = MaterialTheme.typography.titleMedium,
                            color = semantic.onExpenseContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("dashboard_total_expense"),
                        )
                        Text(
                            text = "${summary.expenseCount} transaksi",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.onExpenseContainer.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }

        // 6. Active Budget Alert Banner (PRD 8.3 — 80% / 100%)
        if (alertBudgets.isNotEmpty()) {
            item {
                val topAlert = alertBudgets.first()
                val isOver = topAlert.alertLevel == BudgetAlertLevel.EXCEEDED_100
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOver) semantic.expenseContainer else semantic.warningContainer,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.clickable { onNavigateToAnalytics() },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Peringatan anggaran",
                            tint = if (isOver) semantic.expense else semantic.warning,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOver) {
                                    "Anggaran ${topAlert.budget.categoryNameSnapshot} terlampaui!"
                                } else {
                                    "Anggaran ${topAlert.budget.categoryNameSnapshot} mencapai ${Formatters.formatPercent(topAlert.usagePercent)}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOver) semantic.onExpenseContainer else semantic.onWarningContainer,
                            )
                            Text(
                                text = if (isOver) {
                                    "Melewati batas sebesar ${Formatters.formatRupiah(topAlert.overBudgetAmount)} (${Formatters.formatRupiah(topAlert.realizedAmount)} / ${Formatters.formatRupiah(topAlert.budget.limitAmount)})."
                                } else {
                                    "Realisasi ${Formatters.formatRupiah(topAlert.realizedAmount)} dari batas ${Formatters.formatRupiah(topAlert.budget.limitAmount)}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOver) semantic.onExpenseContainer else semantic.onWarningContainer,
                            )
                        }
                    }
                }
            }
        }

        // 7. Quick Actions Row (PRD 3.2 — crisp vertical icon-over-label tiles)
        item {
            val tileCorner = if (isCozy) 22.dp else 16.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardQuickActionTile(
                    label = "Masuk",
                    icon = Icons.Filled.Add,
                    containerColor = semantic.incomeContainer,
                    iconBgColor = semantic.income.copy(alpha = 0.16f),
                    contentColor = semantic.onIncomeContainer,
                    cornerRadius = tileCorner,
                    onClick = { onQuickAddTransaction(TransactionType.INCOME) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_income_button"),
                )
                DashboardQuickActionTile(
                    label = "Keluar",
                    icon = Icons.Filled.Remove,
                    containerColor = semantic.expenseContainer,
                    iconBgColor = semantic.expense.copy(alpha = 0.16f),
                    contentColor = semantic.onExpenseContainer,
                    cornerRadius = tileCorner,
                    onClick = { onQuickAddTransaction(TransactionType.EXPENSE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_expense_button"),
                )
                DashboardQuickActionTile(
                    label = "Smart AI",
                    icon = Icons.Filled.AutoAwesome,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconBgColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    cornerRadius = tileCorner,
                    onClick = onOpenSmartInput,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_smart_input_button"),
                )
                DashboardQuickActionTile(
                    label = "Analisis",
                    icon = Icons.Filled.BarChart,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    iconBgColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    cornerRadius = tileCorner,
                    onClick = onNavigateToAnalytics,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_open_analytics_button"),
                )
            }
        }

        // 8. Empty State vs Data Cards (PRD 3.4 — never show fake numbers)
        if (summary.totalTransactions == 0) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "Belum ada transaksi di ${Formatters.formatPeriodLabel(uiState.selectedPeriodKey)}",
                    description = if (summary.openingBalanceConfigured) {
                        "Saldo awal Anda tercatat sebesar ${Formatters.formatRupiah(summary.openingBalance)}. Catat pemasukan atau pengeluaran pertama untuk mulai memantau arus kas."
                    } else {
                        "Atur saldo awal periode atau catat transaksi pertama Anda menggunakan input manual maupun Smart Input."
                    },
                    actionLabel = "Catat Transaksi Pertama",
                    onAction = { onQuickAddTransaction(TransactionType.EXPENSE) },
                )
            }
        } else {
            // Cashflow Chart
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionHeader(
                            title = "Grafik Arus Kas",
                            actionLabel = "Detail",
                            onAction = onNavigateToAnalytics,
                        )
                        Spacer(Modifier.height(6.dp))
                        CashflowBarChart(
                            buckets = dailyBuckets,
                            periodSubtitle = Formatters.formatPeriodLabel(uiState.selectedPeriodKey),
                        )
                    }
                }
            }

            // Dominant Category Summary
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Ringkasan Kategori Dominan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (summary.expenseBreakdown.isNotEmpty()) {
                            Text(
                                text = "Pengeluaran Terbesar",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.expense,
                            )
                            summary.expenseBreakdown.take(3).forEach { cat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${cat.categoryName} (${cat.transactionCount}x)",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "${Formatters.formatRupiah(cat.totalAmount, compactRp)} • ${Formatters.formatPercent(cat.percentage)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        if (summary.incomeBreakdown.isNotEmpty()) {
                            if (summary.expenseBreakdown.isNotEmpty()) {
                                HorizontalDivider()
                            }
                            Text(
                                text = "Pemasukan Terbesar",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.income,
                            )
                            summary.incomeBreakdown.take(3).forEach { cat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${cat.categoryName} (${cat.transactionCount}x)",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = "${Formatters.formatRupiah(cat.totalAmount, compactRp)} • ${Formatters.formatPercent(cat.percentage)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Transactions
            item {
                SectionHeader(
                    title = "Transaksi Terbaru",
                    actionLabel = "Lihat Semua",
                    onAction = onNavigateToTransactions,
                )
            }
            items(recentTransactions, key = { it.transaction.id }) { item ->
                val tx = item.transaction
                val isInc = tx.transactionType == TransactionType.INCOME
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTransaction(tx) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isInc) semantic.incomeContainer else semantic.expenseContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isInc) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = tx.transactionType.labelId,
                                tint = if (isInc) semantic.income else semantic.expense,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx.description,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${tx.categoryNameSnapshot} • ${Formatters.formatDate(tx.dateMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatSignedRupiah(tx.amount, isInc),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isInc) semantic.income else semantic.expense,
                            )
                            Text(
                                text = "Saldo ${Formatters.formatRupiah(item.runningBalanceAfter, compactRp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 9. Collapsible Monthly History Panel (PRD 3.2)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { historyExpanded = !historyExpanded }
                            .padding(16.dp)
                            .testTag("collapsible_monthly_history_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Riwayat Bulanan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${uiState.monthlyHistory.size} periode tercatat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = if (historyExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (historyExpanded) "Tutup riwayat bulanan" else "Buka riwayat bulanan",
                        )
                    }

                    AnimatedVisibility(visible = historyExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (uiState.monthlyHistory.isEmpty()) {
                                Text(
                                    text = "Belum ada riwayat periode yang tersimpan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                uiState.monthlyHistory.forEach { row ->
                                    val active = row.periodKey == uiState.selectedPeriodKey
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectPeriod(row.periodKey) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (active) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = Formatters.formatPeriodLabel(row.periodKey),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                SemanticBadge(
                                                    text = "Akhir: ${Formatters.formatRupiah(row.closingBalance, compactRp)}",
                                                    containerColor = semantic.infoContainer,
                                                    contentColor = semantic.onInfoContainer,
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = "Awal: ${Formatters.formatRupiah(row.openingBalance, compactRp)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "+${Formatters.formatRupiah(row.totalIncome, compactRp)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = semantic.income,
                                                )
                                                Text(
                                                    text = "−${Formatters.formatRupiah(row.totalExpense, compactRp)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = semantic.expense,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun DashboardQuickActionTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    iconBgColor: Color,
    contentColor: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.defaultMinSize(minHeight = 68.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(iconBgColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
