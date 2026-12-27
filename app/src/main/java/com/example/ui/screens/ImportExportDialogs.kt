package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.export.CsvCodec
import com.example.data.export.CsvRawTable
import com.example.data.export.JsonBackupPreview
import com.example.data.local.CategoryEntity
import com.example.data.local.TransactionEntity
import com.example.domain.Formatters
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.ExportDateRange
import com.example.ui.viewmodel.ExportFormat
import java.util.Calendar

@Composable
fun CsvImportDialog(
    rawTable: CsvRawTable,
    categories: List<CategoryEntity>,
    existingTransactions: List<TransactionEntity>,
    onDismiss: () -> Unit,
    onConfirmImport: (List<TransactionEntity>, Int) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var mapping by remember(rawTable) { mutableStateOf(CsvCodec.guessMapping(rawTable.headers)) }
    val categoryOverrides = remember { mutableStateMapOf<String, String>() }

    val preview = remember(rawTable, mapping, categoryOverrides.toMap(), existingTransactions) {
        CsvCodec.validateAndPreview(
            table = rawTable,
            mapping = mapping,
            categories = categories,
            categoryOverrides = categoryOverrides.toMap(),
            existingActiveTransactions = existingTransactions,
        )
    }

    val rowsToImport = remember(preview) { preview.importableTransactions }
    val duplicateRows = remember(preview) { preview.validRows.filter { it.isPotentialDuplicate } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impor CSV • Pemetaan & Validasi", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Cocokkan kolom berkas CSV Anda (${rawTable.rows.size} baris). Baris yang gagal validasi tidak akan dimasukkan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Column Mapping Selectors (PRD 13.2)
                ColumnMappingRow("Kolom Tanggal", rawTable.headers, mapping.dateColumn) {
                    mapping = mapping.copy(dateColumn = it)
                }
                ColumnMappingRow("Kolom Jenis", rawTable.headers, mapping.typeColumn) {
                    mapping = mapping.copy(typeColumn = it)
                }
                ColumnMappingRow("Kolom Deskripsi", rawTable.headers, mapping.descriptionColumn) {
                    mapping = mapping.copy(descriptionColumn = it)
                }
                ColumnMappingRow("Kolom Kategori", rawTable.headers, mapping.categoryColumn) {
                    mapping = mapping.copy(categoryColumn = it)
                }
                ColumnMappingRow("Kolom Nominal", rawTable.headers, mapping.amountColumn) {
                    mapping = mapping.copy(amountColumn = it)
                }

                // Category mapping for unrecognized source categories
                if (preview.unmappedCategories.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Pemetaan Kategori Tidak Dikenal",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val allCatNames = categories.filter { it.isActive }.map { it.name }.distinct()
                    preview.unmappedCategories.take(5).forEach { srcCat ->
                        var expanded by remember { mutableStateOf(false) }
                        val mappedTo = categoryOverrides[srcCat] ?: "Lainnya"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("'$srcCat' ->", style = MaterialTheme.typography.bodySmall)
                            Box {
                                OutlinedButton(onClick = { expanded = true }) {
                                    Text(mappedTo, style = MaterialTheme.typography.labelSmall)
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    allCatNames.forEach { targetName ->
                                        DropdownMenuItem(
                                            text = { Text(targetName) },
                                            onClick = {
                                                categoryOverrides[srcCat] = targetName
                                                expanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Validation summary (PRD 13.3 — duplicates always skipped on CSV import)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Ringkasan Validasi", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("• Data baru siap diimpor: ${rowsToImport.size} transaksi", style = MaterialTheme.typography.bodySmall, color = semantic.income, fontWeight = FontWeight.Bold)
                        Text("• Sudah ada / duplikat (otomatis dilewati): ${preview.duplicateCount}", style = MaterialTheme.typography.bodySmall, color = semantic.warning)
                        Text("• Baris bermasalah (dilewati): ${preview.errorRows.size}", style = MaterialTheme.typography.bodySmall, color = semantic.expense)
                    }
                }

                if (duplicateRows.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = semantic.warningContainer),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Data yang sudah ada atau ganda di dalam CSV otomatis dilewati agar tidak terinput double.",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.onWarningContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            duplicateRows.take(3).forEach { dup ->
                                val tx = dup.transaction
                                if (tx != null) {
                                    Text(
                                        text = "Baris ${dup.rowNumber}: ${tx.description} (${Formatters.formatRupiah(tx.amount)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.onWarningContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                if (preview.errorRows.isNotEmpty()) {
                    Text("Contoh Baris Bermasalah:", style = MaterialTheme.typography.labelMedium, color = semantic.expense)
                    preview.errorRows.take(4).forEach { err ->
                        Text(
                            text = "Baris ${err.rowNumber}: ${err.errorMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.expense,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = rowsToImport.isNotEmpty(),
                onClick = {
                    onConfirmImport(rowsToImport, preview.duplicateCount)
                    onDismiss()
                },
                modifier = Modifier.testTag("csv_confirm_import_button"),
            ) {
                Text(
                    if (rowsToImport.isEmpty() && preview.duplicateCount > 0) {
                        "Semua Sudah Ada"
                    } else {
                        "Konfirmasi Impor (${rowsToImport.size})"
                    },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun ColumnMappingRow(
    label: String,
    headers: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedHeader = headers.getOrNull(selectedIndex) ?: "-"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(selectedHeader, style = MaterialTheme.typography.labelSmall)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                headers.forEachIndexed { index, name ->
                    DropdownMenuItem(
                        text = { Text("${index + 1}. $name") },
                        onClick = {
                            onSelect(index)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun JsonRestorePreviewDialog(
    preview: JsonBackupPreview,
    onDismiss: () -> Unit,
    onRestore: (replaceExisting: Boolean) -> Unit,
) {
    val semantic = CatatTheme.semantic
    val snap = preview.snapshot

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = semantic.warning) },
        title = { Text("Pratinjau Pemulihan Backup JSON", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dibuat pada: ${Formatters.formatDateTimeWithZone(preview.exportedAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Isi Cadangan:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("• Transaksi: ${snap.transactions.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Kategori: ${snap.categories.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Saldo Awal Periode: ${snap.monthlyBalances.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Anggaran: ${snap.budgets.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Target Tabungan: ${snap.savingsGoals.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Utang/Piutang: ${snap.debts.size} (${snap.debtInstallments.size} cicilan)", style = MaterialTheme.typography.bodySmall)
                        Text("• Transaksi Berulang: ${snap.recurring.size}", style = MaterialTheme.typography.bodySmall)
                        Text("• Riwayat AI Auditor: ${snap.aiAuditReports.size}", style = MaterialTheme.typography.bodySmall)
                        preview.profile?.let { p ->
                            val avatarNote = if (!p.customAvatarBase64.isNullOrBlank()) " (termasuk foto galeri)" else " (avatar preset)"
                            Text("• Profil & Avatar: ${p.displayName}$avatarNote", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(
                    text = "Pilih 'Gabungkan' untuk menambahkan tanpa menghapus data saat ini, atau 'Ganti Semua' untuk menimpa seluruh data lokal dengan cadangan ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.warning,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onRestore(true)
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                ) {
                    Text("Ganti Semua")
                }
                Button(
                    onClick = {
                        onRestore(false)
                        onDismiss()
                    },
                ) {
                    Text("Gabungkan")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun PinLockScreen(
    displayName: String,
    onVerifyPin: (String) -> Boolean,
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.widthIn(max = 400.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Kunci PIN Catat Uangku",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text("Catat Uangku Terkunci", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Halo, $displayName. Masukkan PIN aplikasi Anda untuk membuka catatan keuangan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            pinInput = raw.filter(Char::isDigit).take(6)
                            errorMsg = null
                        },
                        label = { Text("PIN Aplikasi (4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_lock_input"),
                    )
                    if (errorMsg != null) {
                        Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            if (!onVerifyPin(pinInput)) {
                                errorMsg = "PIN tidak sesuai. Silakan coba lagi."
                                pinInput = ""
                            }
                        },
                        enabled = pinInput.length >= 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_unlock_button"),
                    ) {
                        Text("Buka Aplikasi")
                    }
                }
            }
        }
    }
}

private enum class ExportRangePreset(val label: String) {
    CURRENT_MONTH("Bulan Ini"),
    LAST_7_DAYS("7 Hari"),
    LAST_30_DAYS("30 Hari"),
    ALL_DATA("Semua Data"),
    CUSTOM("Custom"),
}

private fun localStartOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun localEndOfDay(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

private fun monthBounds(periodKey: String): Pair<Long, Long> {
    val (year, month) = Formatters.parsePeriod(periodKey)
    val start = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val end = (start.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return start.timeInMillis to end.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportDateRangeDialog(
    format: ExportFormat,
    selectedPeriodKey: String,
    activeTransactions: List<TransactionEntity>,
    onDismiss: () -> Unit,
    onConfirm: (ExportDateRange) -> Unit,
) {
    val (monthStart, monthEnd) = remember(selectedPeriodKey) { monthBounds(selectedPeriodKey) }
    val defaultPreset = if (format == ExportFormat.JSON) ExportRangePreset.ALL_DATA else ExportRangePreset.CURRENT_MONTH

    var preset by remember(format) { mutableStateOf(defaultPreset) }
    var startMillis by remember(selectedPeriodKey) { mutableLongStateOf(monthStart) }
    var endMillis by remember(selectedPeriodKey) { mutableLongStateOf(monthEnd) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val effectiveRange = remember(preset, startMillis, endMillis, selectedPeriodKey) {
        when (preset) {
            ExportRangePreset.CURRENT_MONTH -> ExportDateRange(
                startMillis = monthStart,
                endMillis = monthEnd,
                label = Formatters.formatPeriodLabel(selectedPeriodKey),
                fileTag = selectedPeriodKey,
                isCurrentMonth = true,
            )
            ExportRangePreset.ALL_DATA -> ExportDateRange(
                startMillis = null,
                endMillis = null,
                label = "Semua Data",
                fileTag = "Semua",
                isCurrentMonth = false,
            )
            else -> {
                val safeStart = localStartOfDay(minOf(startMillis, endMillis))
                val safeEnd = localEndOfDay(maxOf(startMillis, endMillis))
                ExportDateRange(
                    startMillis = safeStart,
                    endMillis = safeEnd,
                    label = "${Formatters.formatDate(safeStart)} s.d. ${Formatters.formatDate(safeEnd)}",
                    fileTag = "${Formatters.formatIsoDate(safeStart)}_sd_${Formatters.formatIsoDate(safeEnd)}",
                    isCurrentMonth = false,
                )
            }
        }
    }

    val matchingCount = remember(activeTransactions, effectiveRange) {
        activeTransactions.count { tx ->
            tx.deletedAt == null &&
                (effectiveRange.startMillis == null || tx.dateMillis >= effectiveRange.startMillis) &&
                (effectiveRange.endMillis == null || tx.dateMillis <= effectiveRange.endMillis)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("Ekspor ${format.label}", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Pilih rentang tanggal transaksi yang ingin diekspor:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ExportRangePreset.entries.forEach { option ->
                        FilterChip(
                            selected = preset == option,
                            onClick = {
                                preset = option
                                val todayEnd = localEndOfDay(System.currentTimeMillis())
                                when (option) {
                                    ExportRangePreset.CURRENT_MONTH -> {
                                        startMillis = monthStart
                                        endMillis = monthEnd
                                    }
                                    ExportRangePreset.LAST_7_DAYS -> {
                                        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
                                        startMillis = localStartOfDay(cal.timeInMillis)
                                        endMillis = todayEnd
                                    }
                                    ExportRangePreset.LAST_30_DAYS -> {
                                        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -29) }
                                        startMillis = localStartOfDay(cal.timeInMillis)
                                        endMillis = todayEnd
                                    }
                                    ExportRangePreset.ALL_DATA -> Unit
                                    ExportRangePreset.CUSTOM -> Unit
                                }
                            },
                            label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("export_preset_${option.name.lowercase()}"),
                        )
                    }
                }

                if (preset != ExportRangePreset.ALL_DATA) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showStartPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_start_date_button"),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "Dari Tanggal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    Formatters.formatDate(startMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showEndPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_end_date_button"),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "Sampai Tanggal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    Formatters.formatDate(endMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "Rentang: ${effectiveRange.label}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "$matchingCount transaksi aktif termasuk dalam rentang ini.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (format == ExportFormat.JSON && preset != ExportRangePreset.ALL_DATA) {
                            Text(
                                "Catatan: Backup JSON rentang tanggal tetap menyertakan daftar kategori & pengaturan agar aman saat Restore.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(effectiveRange) },
                modifier = Modifier.testTag("export_confirm_button"),
            ) {
                Text("Pilih Lokasi & Ekspor")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )

    if (showStartPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(startMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utc ->
                            val picked = localStartOfDay(Formatters.utcDatePickerMillisToLocalNoon(utc))
                            startMillis = picked
                            if (picked > endMillis) {
                                endMillis = localEndOfDay(picked)
                            }
                            preset = ExportRangePreset.CUSTOM
                        }
                        showStartPicker = false
                    },
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(endMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utc ->
                            val picked = localEndOfDay(Formatters.utcDatePickerMillisToLocalNoon(utc))
                            endMillis = picked
                            if (picked < startMillis) {
                                startMillis = localStartOfDay(picked)
                            }
                            preset = ExportRangePreset.CUSTOM
                        }
                        showEndPicker = false
                    },
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
