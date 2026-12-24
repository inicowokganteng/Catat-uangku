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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
