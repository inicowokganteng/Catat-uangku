package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PeriodSelectorBar
import com.example.ui.components.RupiahOutlinedTextField
import com.example.ui.components.SemanticBadge
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.CatatUangkuUiState

enum class TransactionSort(val label: String) {
    NEWEST("Tanggal Terbaru"),
    OLDEST("Tanggal Terlama"),
    AMOUNT_DESC("Nominal Terbesar"),
    AMOUNT_ASC("Nominal Terkecil"),
}

@Composable
fun TransactionsScreen(
    uiState: CatatUangkuUiState,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onOpenAddManual: () -> Unit,
    onOpenSmartInput: () -> Unit,
    onOpenCsvImport: () -> Unit,
    onExportCsv: () -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onSoftDeleteTransaction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = CatatTheme.semantic
    val summary = uiState.periodSummary

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf<String?>(null) } // null, INCOME, EXPENSE
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var minAmountText by rememberSaveable { mutableStateOf("") }
    var maxAmountText by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(TransactionSort.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showAmountFilterDialog by remember { mutableStateOf(false) }
    var selectedDetailTx by remember { mutableStateOf<TransactionEntity?>(null) }

    val periodTransactions = remember(summary) {
        summary.runningItemsChronological.map { it.transaction }
    }
    val availableCategoriesInPeriod = remember(periodTransactions) {
        periodTransactions.map { it.categoryNameSnapshot }.distinct().sorted()
    }

    LaunchedEffect(uiState.selectedPeriodKey, availableCategoriesInPeriod) {
        if (categoryFilter != null && categoryFilter !in availableCategoriesInPeriod) {
            categoryFilter = null
        }
    }

    val minAmount = Formatters.parseRupiahDigits(minAmountText)
    val maxAmount = Formatters.parseRupiahDigits(maxAmountText)

    val filteredTransactions = remember(
        periodTransactions,
        searchQuery,
        typeFilter,
        categoryFilter,
        minAmount,
        maxAmount,
        sortMode,
    ) {
        val base = periodTransactions.filter { tx ->
            val matchQuery = searchQuery.isBlank() ||
                tx.description.contains(searchQuery, ignoreCase = true) ||
                tx.notes.contains(searchQuery, ignoreCase = true) ||
                tx.categoryNameSnapshot.contains(searchQuery, ignoreCase = true)
            val matchType = typeFilter == null || tx.type == typeFilter
            val matchCategory = categoryFilter == null || tx.categoryNameSnapshot == categoryFilter
            val matchMin = minAmount == null || tx.amount >= minAmount
            val matchMax = maxAmount == null || tx.amount <= maxAmount
            matchQuery && matchType && matchCategory && matchMin && matchMax
        }
        when (sortMode) {
            TransactionSort.NEWEST -> base.sortedWith(
                compareByDescending<TransactionEntity> { it.dateMillis }
                    .thenByDescending { it.createdAt },
            )
            TransactionSort.OLDEST -> base.sortedWith(
                compareBy<TransactionEntity> { it.dateMillis }
                    .thenBy { it.createdAt },
            )
            TransactionSort.AMOUNT_DESC -> base.sortedByDescending { it.amount }
            TransactionSort.AMOUNT_ASC -> base.sortedBy { it.amount }
        }
    }

    val isFiltered = searchQuery.isNotBlank() ||
        typeFilter != null ||
        categoryFilter != null ||
        minAmount != null ||
        maxAmount != null

    if (showAmountFilterDialog) {
        var draftMinText by remember { mutableStateOf(minAmountText) }
        var draftMaxText by remember { mutableStateOf(maxAmountText) }
        var rangeError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAmountFilterDialog = false },
            title = { Text("Filter Nominal", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RupiahOutlinedTextField(
                        digitsValue = draftMinText,
                        onDigitsChange = {
                            draftMinText = it
                            rangeError = null
                        },
                        label = "Nominal Minimal (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    RupiahOutlinedTextField(
                        digitsValue = draftMaxText,
                        onDigitsChange = {
                            draftMaxText = it
                            rangeError = null
                        },
                        label = "Nominal Maksimal (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (rangeError != null) {
                        Text(
                            text = rangeError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedMin = Formatters.parseRupiahDigits(draftMinText)
                        val parsedMax = Formatters.parseRupiahDigits(draftMaxText)
                        if (parsedMin != null && parsedMax != null && parsedMin > parsedMax) {
                            rangeError = "Nominal minimal tidak boleh lebih besar dari nominal maksimal."
                        } else {
                            minAmountText = draftMinText
                            maxAmountText = draftMaxText
                            showAmountFilterDialog = false
                        }
                    },
                ) { Text("Terapkan") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        minAmountText = ""
                        maxAmountText = ""
                        showAmountFilterDialog = false
                    },
                ) {
                    Text("Reset")
                }
            },
        )
    }

    selectedDetailTx?.let { tx ->
        val runningAfter = summary.runningBalanceById[tx.id]
        TransactionDetailDialog(
            transaction = tx,
            runningBalanceAfter = runningAfter,
            onDismiss = { selectedDetailTx = null },
            onEdit = {
                selectedDetailTx = null
                onEditTransaction(tx)
            },
            onSoftDelete = {
                selectedDetailTx = null
                onSoftDeleteTransaction(tx.id)
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("transactions_list"),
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

        // Quick action toolbar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenAddManual,
                    modifier = Modifier.testTag("tx_add_manual_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manual")
                }
                FilledTonalButton(
                    onClick = onOpenSmartInput,
                    modifier = Modifier.testTag("tx_smart_input_button"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Smart Input")
                }
                OutlinedButton(
                    onClick = onOpenCsvImport,
                    modifier = Modifier.testTag("tx_import_csv_button"),
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Impor CSV")
                }
                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier.testTag("tx_export_csv_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ekspor CSV")
                }
            }
        }

        // Search + Sort bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari deskripsi, kategori, catatan...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Cari transaksi") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Bersihkan pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_search_input"),
                )

                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("tx_sort_button"),
                    ) {
                        Icon(Icons.Filled.Sort, contentDescription = "Urutkan transaksi")
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                    ) {
                        TransactionSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option.label,
                                        fontWeight = if (sortMode == option) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    sortMode = option
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }
            }
        }

        // Filter chips (Type, Amount, Categories)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = typeFilter == null,
                    onClick = { typeFilter = null },
                    label = { Text("Semua") },
                )
                FilterChip(
                    selected = typeFilter == TransactionType.INCOME.name,
                    onClick = {
                        typeFilter = if (typeFilter == TransactionType.INCOME.name) null else TransactionType.INCOME.name
                    },
                    label = { Text("Pemasukan") },
                )
                FilterChip(
                    selected = typeFilter == TransactionType.EXPENSE.name,
                    onClick = {
                        typeFilter = if (typeFilter == TransactionType.EXPENSE.name) null else TransactionType.EXPENSE.name
                    },
                    label = { Text("Pengeluaran") },
                )
                FilterChip(
                    selected = minAmount != null || maxAmount != null,
                    onClick = { showAmountFilterDialog = true },
                    leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Nominal") },
                )
                availableCategoriesInPeriod.forEach { catName ->
                    FilterChip(
                        selected = categoryFilter == catName,
                        onClick = {
                            categoryFilter = if (categoryFilter == catName) null else catName
                        },
                        label = { Text(catName) },
                    )
                }
            }
        }

        // Filtered summary banner (PRD 3.3: explicitly labeled as filter result, never alters total period balance)
        if (isFiltered) {
            item {
                val filteredInc = filteredTransactions.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amount }
                val filteredExp = filteredTransactions.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amount }
                Card(
                    colors = CardDefaults.cardColors(containerColor = semantic.infoContainer),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hasil Filter (${filteredTransactions.size} transaksi)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onInfoContainer,
                            )
                            Text(
                                text = "Masuk ${Formatters.formatRupiah(filteredInc)} • Keluar ${Formatters.formatRupiah(filteredExp)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onInfoContainer,
                            )
                        }
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                typeFilter = null
                                categoryFilter = null
                                minAmountText = ""
                                maxAmountText = ""
                            },
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }
        }

        // Transaction Items
        if (filteredTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.ReceiptLong,
                    title = if (isFiltered) "Tidak ada transaksi cocok" else "Belum ada transaksi periode ini",
                    description = if (isFiltered) {
                        "Ubah kata kunci pencarian atau reset filter untuk melihat transaksi lain."
                    } else {
                        "Tambahkan transaksi secara manual, pakai Smart Input (teks/struk/suara), atau impor dari file CSV."
                    },
                    actionLabel = if (isFiltered) "Reset Filter" else "Tambah Transaksi",
                    onAction = {
                        if (isFiltered) {
                            searchQuery = ""
                            typeFilter = null
                            categoryFilter = null
                            minAmountText = ""
                            maxAmountText = ""
                        } else {
                            onOpenAddManual()
                        }
                    },
                )
            }
        } else {
            items(filteredTransactions, key = { it.id }) { tx ->
                val isInc = tx.transactionType == TransactionType.INCOME
                val running = summary.runningBalanceById[tx.id] ?: summary.closingBalance
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedDetailTx = tx }
                        .testTag("tx_item_${tx.id}"),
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
                                .size(42.dp)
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
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = tx.description,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tx.categoryNameSnapshot,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = Formatters.formatDate(tx.dateMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (tx.method.name != "MANUAL" || tx.isTestData) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (tx.method.name != "MANUAL") {
                                        SemanticBadge(
                                            text = tx.method.labelId,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (tx.isTestData) {
                                        SemanticBadge(
                                            text = "Data Uji",
                                            containerColor = semantic.warningContainer,
                                            contentColor = semantic.onWarningContainer,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatSignedRupiah(tx.amount, isInc),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isInc) semantic.income else semantic.expense,
                            )
                            Text(
                                text = "Saldo ${Formatters.formatRupiah(running)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun TransactionDetailDialog(
    transaction: TransactionEntity,
    runningBalanceAfter: Long?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onSoftDelete: () -> Unit,
) {
    val semantic = CatatTheme.semantic
    val isInc = transaction.transactionType == TransactionType.INCOME
    var showDeleteConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Detail Transaksi", fontWeight = FontWeight.Bold)
                SemanticBadge(
                    text = transaction.transactionType.labelId,
                    containerColor = if (isInc) semantic.incomeContainer else semantic.expenseContainer,
                    contentColor = if (isInc) semantic.onIncomeContainer else semantic.onExpenseContainer,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = Formatters.formatSignedRupiah(transaction.amount, isInc),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isInc) semantic.income else semantic.expense,
                )
                HorizontalDivider()
                DetailRow("Deskripsi", transaction.description)
                DetailRow("Kategori (Snapshot)", transaction.categoryNameSnapshot)
                DetailRow("Tanggal", Formatters.formatDate(transaction.dateMillis))
                DetailRow("Metode Input", transaction.method.labelId)
                if (runningBalanceAfter != null) {
                    DetailRow("Saldo Berjalan", Formatters.formatRupiah(runningBalanceAfter))
                }
                if (transaction.notes.isNotBlank()) {
                    DetailRow("Catatan", transaction.notes)
                }
                DetailRow("Diperbarui", Formatters.formatDateTimeWithZone(transaction.updatedAt))

                if (!transaction.attachmentUri.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Lampiran Bukti", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    AsyncImage(
                        model = Uri.parse(transaction.attachmentUri),
                        contentDescription = "Foto bukti struk",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                    modifier = Modifier.testTag("tx_detail_delete_button"),
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus")
                }
                Button(
                    onClick = onEdit,
                    modifier = Modifier.testTag("tx_detail_edit_button"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = semantic.expense,
                )
            },
            title = {
                Text("Hapus Transaksi?", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Apakah Anda yakin ingin menghapus transaksi berikut?",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        color = semantic.expenseContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = transaction.description,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${Formatters.formatSignedRupiah(transaction.amount, isInc)} • ${Formatters.formatDate(transaction.dateMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.expense,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(
                        "Transaksi akan dipindahkan ke Tempat Sampah dan saldo akan dihitung ulang. Anda masih bisa memulihkannya dari Profil > Tempat Sampah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onSoftDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("tx_detail_delete_confirm_button"),
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("tx_detail_delete_cancel_button"),
                ) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
