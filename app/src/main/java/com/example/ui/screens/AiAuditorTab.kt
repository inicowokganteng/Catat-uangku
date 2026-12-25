package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AiAuditReportEntity
import com.example.domain.AuditAnomalyItem
import com.example.domain.AuditDateRangePreset
import com.example.domain.AuditExpenseCategoryReview
import com.example.domain.AuditLeakItem
import com.example.domain.AuditRecommendationItem
import com.example.domain.DeepAuditReportCodec
import com.example.domain.Formatters
import com.example.domain.LeakRiskLevel
import com.example.domain.StructuredAuditReport
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SemanticBadge
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.AiAuditUiState
import com.example.ui.viewmodel.CatatUangkuUiState

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiAuditorTab(
    uiState: CatatUangkuUiState,
    aiAuditState: AiAuditUiState,
    followUpText: String?,
    followUpLoading: Boolean,
    onSelectRangePreset: (AuditDateRangePreset) -> Unit,
    onSetCustomDateRange: (Long, Long) -> Unit,
    onRunAudit: () -> Unit,
    onRunAuditFast: () -> Unit,
    onRefreshAndRetryAudit: () -> Unit = onRunAudit,
    onCancelAudit: () -> Unit,
    onSelectSavedReport: (String) -> Unit,
    onDeleteSavedReport: (String) -> Unit,
    onAskFollowUp: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    val auditRange = uiState.auditDateRange
    val snapshot = uiState.auditRangeSnapshot
    val activeEntity = (aiAuditState as? AiAuditUiState.Ready)?.report ?: uiState.selectedAuditReport
    val decodedActiveReport = remember(activeEntity?.reportMarkdown) {
        activeEntity?.reportMarkdown?.let { DeepAuditReportCodec.decodeOrNull(it) }
    }
    val isActiveReportSameRange = decodedActiveReport != null && decodedActiveReport.rangeKey == auditRange.rangeKey
    val isStale = activeEntity != null &&
        isActiveReportSameRange &&
        activeEntity.dataFingerprint != snapshot.dataFingerprint

    val isAuditLoading = aiAuditState is AiAuditUiState.Loading
    val compactRupiah = uiState.userPreferences.compactRupiah

    var followUpInput by rememberSaveable { mutableStateOf("") }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var pendingDeleteReport by remember { mutableStateOf<AiAuditReportEntity?>(null) }

    // Section collapse states (Leaks & Recommendations expanded by default for instant insight)
    var leaksExpanded by rememberSaveable(activeEntity?.periodKey) { mutableStateOf(true) }
    var spendingExpanded by rememberSaveable(activeEntity?.periodKey) { mutableStateOf(true) }
    var anomaliesExpanded by rememberSaveable(activeEntity?.periodKey) { mutableStateOf(true) }
    var positionExpanded by rememberSaveable(activeEntity?.periodKey) { mutableStateOf(false) }
    var recommendationsExpanded by rememberSaveable(activeEntity?.periodKey) { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Audit Scope & Flexible Date Range Selector Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(semantic.infoContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = semantic.onInfoContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "AI Financial Auditor Mendalam",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Analisis 100% transaksi tanpa terlewat",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SemanticBadge(
                            text = "100% Data",
                            containerColor = semantic.incomeContainer,
                            contentColor = semantic.onIncomeContainer,
                        )
                    }

                    // Preset Range Chips: Bulan Berjalan, 2 Bulan Terakhir, Custom Tanggal
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AuditDateRangePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = auditRange.preset == preset,
                                enabled = !isAuditLoading,
                                onClick = { onSelectRangePreset(preset) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("audit_range_chip_${preset.name.lowercase()}"),
                            )
                        }
                    }

                    // Custom Start & End Date Pickers
                    AnimatedVisibility(visible = auditRange.preset == AuditDateRangePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { pickingStartDate = true },
                                enabled = !isAuditLoading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("audit_custom_start_date"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        "Dari",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        Formatters.formatDate(auditRange.startMillis),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { pickingEndDate = true },
                                enabled = !isAuditLoading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("audit_custom_end_date"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        "Sampai",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        Formatters.formatDate(auditRange.endMillis),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    // Live 100% Data Coverage Preview
                    Surface(
                        color = semantic.infoContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = semantic.onInfoContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Siap Audit 100% • ${snapshot.totalTransactions} transaksi",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = semantic.onInfoContainer,
                                )
                            }
                            Text(
                                text = "${auditRange.label} • ${snapshot.budgets.size} anggaran • ${snapshot.savingsGoals.size} tabungan • ${snapshot.debts.size} utang/piutang",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onInfoContainer,
                            )
                            Text(
                                text = "Rantai 3 model resmi: Gemini 4 Hydrogen → 3.8 Flash → 3.5 Flash-Lite (maks 90 dtk/model). AI hanya membaca data terhitung & tidak pernah mengubah catatan Anda.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.onInfoContainer.copy(alpha = 0.85f),
                            )
                        }
                    }

                    Button(
                        onClick = onRunAudit,
                        enabled = aiAuditState !is AiAuditUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("run_ai_auditor_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (snapshot.totalTransactions > 0) {
                                "Mulai Audit Mendalam (${snapshot.totalTransactions} Transaksi)"
                            } else {
                                "Mulai Audit Mendalam (100% Data)"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // 2. Stale Data Notice (if transactions changed since active report on same range)
        if (isStale && aiAuditState !is AiAuditUiState.Loading) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = semantic.warningContainer),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = semantic.warning)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Data Berubah Sejak Audit Ini Dibuat",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onWarningContainer,
                            )
                            Text(
                                text = "Jalankan audit ulang agar 100% transaksi terbaru ikut dibedah.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onWarningContainer,
                            )
                        }
                        IconButton(onClick = onRunAudit) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "Audit ulang",
                                tint = semantic.onWarningContainer,
                            )
                        }
                    }
                }
            }
        }

        // 3. Loading / Error / Structured Report Content
        when (aiAuditState) {
            is AiAuditUiState.Loading -> {
                item {
                    AuditMultiStageProgressCard(
                        state = aiAuditState,
                        onCancel = onCancelAudit,
                    )
                }
            }

            is AiAuditUiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = semantic.expenseContainer),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Audit Tidak Dapat Diselesaikan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onExpenseContainer,
                            )
                            Text(
                                text = aiAuditState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onExpenseContainer,
                            )
                            if (aiAuditState.isAppCheckError) {
                                Button(
                                    onClick = onRefreshAndRetryAudit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("refresh_appcheck_audit_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Segarkan sesi keamanan AI",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Segarkan Sesi AI & Coba Lagi", fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = onRunAudit,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_ai_auditor_button"),
                                ) {
                                    Text("Coba Rantai 3 Model", color = semantic.onExpenseContainer, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = onRunAuditFast,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_ai_auditor_fast_button"),
                                ) {
                                    Text("Langsung Flash-Lite", color = semantic.onExpenseContainer, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (activeEntity == null) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AutoAwesome,
                            title = "Belum ada audit untuk ${auditRange.label}",
                            description = "Pilih rentang tanggal lalu tekan Mulai Audit Mendalam untuk membedah 100% transaksi, kebocoran dana, anomali, anggaran, tabungan, dan utang/piutang Anda.",
                        )
                    }
                } else if (decodedActiveReport != null) {
                    // Hero Score + Leak Indicator + Coverage Badge
                    item {
                        HeroHealthScoreCard(
                            report = decodedActiveReport,
                            generatedAt = activeEntity.generatedAt,
                            compactRupiah = compactRupiah,
                        )
                    }

                    // Card 1: Bedah Kebocoran Dana
                    item {
                        CollapsibleAuditSectionCard(
                            title = "Bedah Kebocoran Dana",
                            subtitle = "${decodedActiveReport.moneyLeaks.size} pola kebocoran teridentifikasi",
                            icon = Icons.Filled.WaterDrop,
                            accentColor = when (decodedActiveReport.leakRiskLevel) {
                                LeakRiskLevel.HIGH -> semantic.expense
                                LeakRiskLevel.MEDIUM -> semantic.warning
                                LeakRiskLevel.LOW -> semantic.income
                            },
                            expanded = leaksExpanded,
                            onToggle = { leaksExpanded = !leaksExpanded },
                            testTag = "audit_section_leaks",
                        ) {
                            if (decodedActiveReport.moneyLeaks.isEmpty()) {
                                Text(
                                    text = "Bagus! Tidak terdeteksi kebocoran dana berulang yang signifikan pada rentang ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    decodedActiveReport.moneyLeaks.forEach { leak ->
                                        MoneyLeakItemCard(leak = leak)
                                    }
                                }
                            }
                        }
                    }

                    // Card 2: Bedah Pos Pengeluaran & Efisiensi
                    item {
                        CollapsibleAuditSectionCard(
                            title = "Bedah Pos Pengeluaran",
                            subtitle = "${decodedActiveReport.spendingBreakdown.size} pos utama dievaluasi",
                            icon = Icons.Filled.PieChart,
                            accentColor = MaterialTheme.colorScheme.primary,
                            expanded = spendingExpanded,
                            onToggle = { spendingExpanded = !spendingExpanded },
                            testTag = "audit_section_spending",
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (decodedActiveReport.spendingOverview.isNotBlank()) {
                                    Text(
                                        text = decodedActiveReport.spendingOverview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                decodedActiveReport.spendingBreakdown.forEach { item ->
                                    SpendingReviewRow(item = item)
                                }
                            }
                        }
                    }

                    // Card 3: Anomali & Pola Transaksi
                    item {
                        CollapsibleAuditSectionCard(
                            title = "Anomali & Pola Transaksi",
                            subtitle = "${decodedActiveReport.anomalies.size} temuan pola untuk ditinjau",
                            icon = Icons.Filled.ReportProblem,
                            accentColor = semantic.warning,
                            expanded = anomaliesExpanded,
                            onToggle = { anomaliesExpanded = !anomaliesExpanded },
                            testTag = "audit_section_anomalies",
                        ) {
                            if (decodedActiveReport.anomalies.isEmpty()) {
                                Text(
                                    text = "Pola transaksi Anda stabil tanpa anomali ekstrem maupun indikasi duplikasi yang mencolok.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    decodedActiveReport.anomalies.forEach { anomaly ->
                                        AnomalyItemCard(anomaly = anomaly)
                                    }
                                }
                            }
                        }
                    }

                    // Card 4: Anggaran, Tabungan & Utang/Piutang
                    item {
                        CollapsibleAuditSectionCard(
                            title = "Anggaran, Tabungan & Utang/Piutang",
                            subtitle = "Evaluasi keseimbangan kesehatan finansial menyeluruh",
                            icon = Icons.Filled.Savings,
                            accentColor = semantic.info,
                            expanded = positionExpanded,
                            onToggle = { positionExpanded = !positionExpanded },
                            testTag = "audit_section_position",
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PositionSubCard(
                                    icon = Icons.Filled.AccountBalanceWallet,
                                    title = "Kedisiplinan Anggaran",
                                    body = decodedActiveReport.financialPosition.budgetReview,
                                )
                                PositionSubCard(
                                    icon = Icons.Filled.Savings,
                                    title = "Progres Target Tabungan",
                                    body = decodedActiveReport.financialPosition.savingsReview,
                                )
                                PositionSubCard(
                                    icon = Icons.Filled.Warning,
                                    title = "Posisi Utang & Piutang",
                                    body = decodedActiveReport.financialPosition.debtReceivableReview,
                                )
                            }
                        }
                    }

                    // Card 5: Rekomendasi Profesional & Target Hemat + Pesan Suportif
                    item {
                        CollapsibleAuditSectionCard(
                            title = "Rekomendasi & Target Hemat",
                            subtitle = "${decodedActiveReport.recommendations.size} langkah prioritas konkret",
                            icon = Icons.Filled.Lightbulb,
                            accentColor = semantic.income,
                            expanded = recommendationsExpanded,
                            onToggle = { recommendationsExpanded = !recommendationsExpanded },
                            testTag = "audit_section_recommendations",
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                decodedActiveReport.recommendations.forEach { rec ->
                                    RecommendationItemCard(rec = rec)
                                }
                                if (decodedActiveReport.encouragingClosing.isNotBlank()) {
                                    Surface(
                                        color = semantic.incomeContainer.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Favorite,
                                                contentDescription = null,
                                                tint = semantic.income,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(18.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "Catatan Penasihat Pribadi Anda",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = semantic.onIncomeContainer,
                                                )
                                                Text(
                                                    text = decodedActiveReport.encouragingClosing,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = semantic.onIncomeContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Backward-compatible rendering for older v1 markdown audit reports
                    item {
                        LegacyMarkdownReportCard(entity = activeEntity)
                    }
                }
            }
        }

        // 4. Contextual Follow-Up Question Box (only when a report is open)
        if (activeEntity != null && aiAuditState !is AiAuditUiState.Loading) {
            item {
                AuditFollowUpCard(
                    followUpInput = followUpInput,
                    onInputChange = { followUpInput = it },
                    followUpText = followUpText,
                    followUpLoading = followUpLoading,
                    onSend = { query ->
                        if (query.isNotBlank()) {
                            onAskFollowUp(query)
                            followUpInput = ""
                        }
                    },
                )
            }
        }

        // 5. Saved Multi-Range Audit History (Deletable)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Riwayat Audit Tersimpan (${uiState.savedAuditReports.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (uiState.savedAuditReports.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = "Riwayat audit per rentang tanggal akan tersimpan otomatis di sini dan dapat dibuka kembali atau dihapus kapan saja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(uiState.savedAuditReports, key = { it.periodKey }) { reportEntity ->
                SavedAuditHistoryRow(
                    entity = reportEntity,
                    isSelected = activeEntity?.periodKey == reportEntity.periodKey,
                    enabled = !isAuditLoading,
                    onSelect = { onSelectSavedReport(reportEntity.periodKey) },
                    onRequestDelete = { pendingDeleteReport = reportEntity },
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // Custom Start Date Picker Dialog
    if (pickingStartDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(auditRange.startMillis),
        )
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            val newStart = Formatters.utcDatePickerMillisToLocalNoon(utcMs)
                            onSetCustomDateRange(newStart, auditRange.endMillis)
                        }
                        pickingStartDate = false
                    },
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    // Custom End Date Picker Dialog
    if (pickingEndDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(auditRange.endMillis),
        )
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            val newEnd = Formatters.utcDatePickerMillisToLocalNoon(utcMs)
                            onSetCustomDateRange(auditRange.startMillis, newEnd)
                        }
                        pickingEndDate = false
                    },
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    // Delete History Confirmation Dialog
    pendingDeleteReport?.let { target ->
        val decoded = remember(target.reportMarkdown) { DeepAuditReportCodec.decodeOrNull(target.reportMarkdown) }
        val titleLabel = decoded?.rangeLabel ?: Formatters.formatPeriodLabel(target.periodKey)
        AlertDialog(
            onDismissRequest = { pendingDeleteReport = null },
            title = { Text("Hapus Riwayat Audit?") },
            text = {
                Text("Riwayat audit untuk \"$titleLabel\" (${Formatters.formatDateTimeWithZone(target.generatedAt)}) akan dihapus permanen. Data transaksi Anda tidak akan terpengaruh.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedReport(target.periodKey)
                        pendingDeleteReport = null
                    },
                    modifier = Modifier.testTag("confirm_delete_audit_history"),
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteReport = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun AuditMultiStageProgressCard(
    state: AiAuditUiState.Loading,
    onCancel: () -> Unit,
) {
    val semantic = CatatTheme.semantic
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.8.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.stageTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = state.modelLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.info,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_ai_auditor_button"),
                ) {
                    Text("Batalkan", color = MaterialTheme.colorScheme.error)
                }
            }
            if (state.progressFraction != null) {
                LinearProgressIndicator(
                    progress = { state.progressFraction.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
            }
            Text(
                text = state.detailMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroHealthScoreCard(
    report: StructuredAuditReport,
    generatedAt: Long,
    compactRupiah: Boolean,
) {
    val semantic = CatatTheme.semantic
    val scoreColor = when {
        report.healthScore >= 70 -> semantic.income
        report.healthScore >= 45 -> semantic.warning
        else -> semantic.expense
    }
    val leakContainer = when (report.leakRiskLevel) {
        LeakRiskLevel.LOW -> semantic.incomeContainer
        LeakRiskLevel.MEDIUM -> semantic.warningContainer
        LeakRiskLevel.HIGH -> semantic.expenseContainer
    }
    val leakContent = when (report.leakRiskLevel) {
        LeakRiskLevel.LOW -> semantic.onIncomeContainer
        LeakRiskLevel.MEDIUM -> semantic.onWarningContainer
        LeakRiskLevel.HIGH -> semantic.onExpenseContainer
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Header: Range & Timestamp
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = report.rangeLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Dianalisis ${Formatters.formatDateTimeWithZone(generatedAt)} • ${report.modelsTriedSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Animated Radial Score Gauge + Key Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HealthScoreGauge(
                    score = report.healthScore,
                    grade = report.healthGrade,
                    accentColor = scoreColor,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SemanticBadge(
                            text = "100% Teranalisis (${report.analyzedTransactionCount}/${report.totalTransactionCount} tx)",
                            containerColor = semantic.incomeContainer,
                            contentColor = semantic.onIncomeContainer,
                        )
                        SemanticBadge(
                            text = "Kebocoran: ${report.leakRiskLevel.labelId}",
                            containerColor = leakContainer,
                            contentColor = leakContent,
                        )
                    }
                    Surface(
                        color = semantic.incomeContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = "Estimasi Potensi Hemat",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.onIncomeContainer,
                            )
                            Text(
                                text = Formatters.formatRupiah(report.estimatedSavingsPotentialRp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = semantic.income,
                            )
                        }
                    }
                    if (report.batchCount > 1) {
                        Text(
                            text = "Dipindai menyeluruh via ${report.batchCount} batch AI (nol data terpotong)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 4 Verified Cashflow KPI Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactAuditKpiTile(
                    label = "Pemasukan",
                    value = Formatters.formatRupiah(report.totalIncomeRp, compact = compactRupiah),
                    valueColor = semantic.income,
                    modifier = Modifier.weight(1f),
                )
                CompactAuditKpiTile(
                    label = "Pengeluaran",
                    value = Formatters.formatRupiah(report.totalExpenseRp, compact = compactRupiah),
                    valueColor = semantic.expense,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactAuditKpiTile(
                    label = "Arus Kas Bersih",
                    value = Formatters.formatRupiah(report.netCashflowRp, compact = compactRupiah),
                    valueColor = if (report.netCashflowRp >= 0L) semantic.income else semantic.expense,
                    modifier = Modifier.weight(1f),
                )
                CompactAuditKpiTile(
                    label = "Rasio Tabungan",
                    value = report.savingsRatePercent?.let { Formatters.formatPercent(it) } ?: "N/A",
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
            }

            if (report.executiveSummary.isNotBlank()) {
                HorizontalDivider()
                Text(
                    text = report.executiveSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun HealthScoreGauge(
    score: Int,
    grade: String,
    accentColor: Color,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 270f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "health_score_sweep",
    )
    Box(
        modifier = Modifier.size(106.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = accentColor,
                startAngle = 135f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
            )
            Text(
                text = grade,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactAuditKpiTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CollapsibleAuditSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Tutup bagian" else "Buka bagian",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun MoneyLeakItemCard(leak: AuditLeakItem) {
    val semantic = CatatTheme.semantic
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = leak.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${leak.category} • ${leak.frequencyLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = Formatters.formatRupiah(leak.totalAmountRp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = semantic.expense,
                )
            }
            if (leak.analysis.isNotBlank()) {
                Text(
                    text = leak.analysis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (leak.savingTip.isNotBlank()) {
                Surface(
                    color = semantic.incomeContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = semantic.income,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = leak.savingTip,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onIncomeContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpendingReviewRow(item: AuditExpenseCategoryReview) {
    val semantic = CatatTheme.semantic
    val tagLower = item.statusTag.lowercase()
    val (badgeBg, badgeFg) = when {
        "over" in tagLower || "boros" in tagLower || "tinggi" in tagLower ->
            semantic.expenseContainer to semantic.onExpenseContainer
        "dominan" in tagLower || "waspada" in tagLower ->
            semantic.warningContainer to semantic.onWarningContainer
        else -> semantic.incomeContainer to semantic.onIncomeContainer
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    SemanticBadge(text = item.statusTag, containerColor = badgeBg, contentColor = badgeFg)
                }
                Text(
                    text = "${Formatters.formatRupiah(item.totalAmountRp)} (${Formatters.formatPercent(item.sharePercent)})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { (item.sharePercent.toFloat() / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = badgeFg,
            )
            if (item.insight.isNotBlank()) {
                Text(
                    text = item.insight,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AnomalyItemCard(anomaly: AuditAnomalyItem) {
    val semantic = CatatTheme.semantic
    val isFact = anomaly.verificationTag.contains("FAKTA", ignoreCase = true)
    val (bg, fg) = if (anomaly.severity == "HIGH") {
        semantic.expenseContainer to semantic.onExpenseContainer
    } else if (isFact) {
        semantic.infoContainer to semantic.onInfoContainer
    } else {
        semantic.warningContainer to semantic.onWarningContainer
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SemanticBadge(
                text = anomaly.verificationTag,
                containerColor = bg,
                contentColor = fg,
            )
            Text(
                text = anomaly.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            if (anomaly.reference.isNotBlank() && anomaly.reference != "-") {
                Text(
                    text = "Referensi: ${anomaly.reference}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = anomaly.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun PositionSubCard(
    icon: ImageVector,
    title: String,
    body: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun RecommendationItemCard(rec: AuditRecommendationItem) {
    val semantic = CatatTheme.semantic
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${rec.priority}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = rec.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (rec.targetSavingsRp > 0L) {
                    Spacer(Modifier.width(8.dp))
                    SemanticBadge(
                        text = "Hemat ${Formatters.formatRupiah(rec.targetSavingsRp)}",
                        containerColor = semantic.incomeContainer,
                        contentColor = semantic.onIncomeContainer,
                    )
                }
            }
            if (rec.actionStep.isNotBlank()) {
                Text(
                    text = rec.actionStep,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (rec.impact.isNotBlank()) {
                Text(
                    text = "Dampak: ${rec.impact}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun LegacyMarkdownReportCard(entity: AiAuditReportEntity) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Laporan Audit (Format Lama) • ${Formatters.formatPeriodLabel(entity.periodKey)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Dianalisis: ${Formatters.formatDateTimeWithZone(entity.generatedAt)} • ${entity.modelUsed}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            Text(
                text = entity.reportMarkdown,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuditFollowUpCard(
    followUpInput: String,
    onInputChange: (String) -> Unit,
    followUpText: String?,
    followUpLoading: Boolean,
    onSend: (String) -> Unit,
) {
    val quickQuestions = listOf(
        "Pos mana paling mudah dipangkas?",
        "Cara tutup kebocoran terbesar?",
        "Strategi tabungan & utang tercepat?",
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Tanya Lanjutan AI Auditor",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                quickQuestions.forEach { q ->
                    FilterChip(
                        selected = false,
                        enabled = !followUpLoading,
                        onClick = { onSend(q) },
                        label = { Text(q, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = followUpInput,
                    onValueChange = onInputChange,
                    placeholder = { Text("Tanya detail hasil audit ini...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audit_followup_input"),
                )
                IconButton(
                    onClick = { onSend(followUpInput) },
                    enabled = !followUpLoading && followUpInput.isNotBlank(),
                    modifier = Modifier.testTag("audit_followup_send"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim pertanyaan lanjutan")
                }
            }
            if (followUpLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        "Menyiapkan jawaban auditor...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (!followUpText.isNullOrBlank()) {
                HorizontalDivider()
                Text(
                    text = followUpText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SavedAuditHistoryRow(
    entity: AiAuditReportEntity,
    isSelected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val semantic = CatatTheme.semantic
    val decoded = remember(entity.reportMarkdown) { DeepAuditReportCodec.decodeOrNull(entity.reportMarkdown) }
    val title = decoded?.rangeLabel ?: Formatters.formatPeriodLabel(entity.periodKey)
    val subtitle = if (decoded != null) {
        "${Formatters.formatDateTimeWithZone(entity.generatedAt)} • 100% (${decoded.analyzedTransactionCount} tx)"
    } else {
        "${Formatters.formatDateTimeWithZone(entity.generatedAt)} • Format lama"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onSelect)
            .testTag("audit_history_item_${entity.periodKey}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (decoded != null) {
                        val (bg, fg) = when {
                            decoded.healthScore >= 70 -> semantic.incomeContainer to semantic.onIncomeContainer
                            decoded.healthScore >= 45 -> semantic.warningContainer to semantic.onWarningContainer
                            else -> semantic.expenseContainer to semantic.onExpenseContainer
                        }
                        SemanticBadge(
                            text = "Skor ${decoded.healthScore}",
                            containerColor = bg,
                            contentColor = fg,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onRequestDelete,
                enabled = enabled,
                modifier = Modifier.testTag("delete_audit_history_${entity.periodKey}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Hapus riwayat audit",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
