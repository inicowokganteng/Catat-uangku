package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.DebtType
import com.example.data.local.RecurringFrequency
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RupiahOutlinedTextField
import com.example.ui.components.SemanticBadge
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.CatatUangkuUiState

@Composable
fun FinanceToolsPanel(
    uiState: CatatUangkuUiState,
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
) {
    var selectedTool by rememberSaveable { mutableIntStateOf(0) }
    val tools = listOf("Tabungan", "Utang/Piutang", "Berulang & Kalender")

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tools.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTool == idx,
                    onClick = { selectedTool = idx },
                    label = { Text(label) },
                )
            }
        }

        when (selectedTool) {
            0 -> SavingsGoalsSection(
                goals = uiState.savingsGoals,
                onSave = onSaveSavingsGoal,
                onContribute = onContributeSavingsGoal,
                onDelete = onDeleteSavingsGoal,
            )

            1 -> DebtsReceivablesSection(
                debts = uiState.debts,
                installments = uiState.debtInstallments,
                onAddDebt = onAddDebt,
                onRecordInstallment = onRecordDebtInstallment,
                onDeleteDebt = onDeleteDebt,
            )

            else -> RecurringAndCalendarSection(
                recurring = uiState.recurringTransactions,
                debts = uiState.debts,
                installments = uiState.debtInstallments,
                categories = uiState.categories,
                onSaveRecurring = onSaveRecurring,
                onConfirmRecurring = onConfirmRecurring,
                onSkipRecurring = onSkipRecurring,
                onDeleteRecurring = onDeleteRecurring,
            )
        }
    }
}

@Composable
private fun SavingsGoalsSection(
    goals: List<SavingsGoalEntity>,
    onSave: (SavingsGoalEntity) -> Unit,
    onContribute: (SavingsGoalEntity, Long) -> Unit,
    onDelete: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var showAddDialog by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var pendingDeleteGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }

    pendingDeleteGoal?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteGoal = null },
            title = { Text("Hapus Target Tabungan?") },
            text = { Text("Target '${target.name}' (${Formatters.formatRupiah(target.currentAmount)} / ${Formatters.formatRupiah(target.targetAmount)}) akan dihapus.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(target.id)
                        pendingDeleteGoal = null
                    },
                ) { Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGoal = null }) { Text("Batal") }
            },
        )
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Target Tabungan Baru", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorText = null
                        },
                        label = { Text("Nama Target (mis. Dana Darurat)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    RupiahOutlinedTextField(
                        digitsValue = targetText,
                        onDigitsChange = {
                            targetText = it
                            errorText = null
                        },
                        label = "Nominal Target (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan (Opsional)") }, modifier = Modifier.fillMaxWidth())
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = Formatters.parseRupiahDigits(targetText) ?: 0L
                        when {
                            name.isBlank() -> errorText = "Nama target wajib diisi."
                            target <= 0L -> errorText = "Nominal target harus lebih besar dari Rp0."
                            else -> {
                                onSave(SavingsGoalEntity(name = name.trim(), targetAmount = target, notes = notes.trim()))
                                showAddDialog = false
                            }
                        }
                    },
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } },
        )
    }

    contributeTarget?.let { goal ->
        var amountText by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text("Tambah Alokasi ke ${goal.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Kontribusi ini menambah progres target tabungan secara internal tanpa menambah total pengeluaran konsumsi agar tidak terjadi penghitungan ganda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RupiahOutlinedTextField(
                        digitsValue = amountText,
                        onDigitsChange = {
                            amountText = it
                            errorText = null
                        },
                        label = "Nominal Alokasi (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = Formatters.parseRupiahDigits(amountText) ?: 0L
                        if (amt <= 0L) {
                            errorText = "Nominal alokasi harus lebih besar dari Rp0."
                        } else {
                            onContribute(goal, amt)
                            contributeTarget = null
                        }
                    },
                ) { Text("Simpan Alokasi") }
            },
            dismissButton = { TextButton(onClick = { contributeTarget = null }) { Text("Batal") } },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Explicit transparency rule (PRD 9.2)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = semantic.infoContainer), shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = semantic.onInfoContainer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Target tabungan adalah alat pemantauan tujuan (bukan rekening bank). Kontribusi tabungan tidak otomatis dihitung sebagai pengeluaran konsumsi pada laporan utama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onInfoContainer,
                    )
                }
            }
        }

        item {
            Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buat Target Tabungan")
            }
        }

        if (goals.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "Belum ada target tabungan",
                    description = "Buat target seperti Dana Darurat, Perjalanan, atau Pembelian Barang untuk memantau progres secara terpisah.",
                )
            }
        } else {
            items(goals, key = { it.id }) { goal ->
                val pct = if (goal.targetAmount > 0L) (goal.currentAmount.toDouble() * 100.0 / goal.targetAmount.toDouble()) else 0.0
                val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0L)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(goal.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (goal.notes.isNotBlank()) {
                                    Text(goal.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            SemanticBadge(
                                text = if (goal.isCompleted) "Tercapai" else Formatters.formatPercent(pct),
                                containerColor = if (goal.isCompleted) semantic.incomeContainer else semantic.infoContainer,
                                contentColor = if (goal.isCompleted) semantic.onIncomeContainer else semantic.onInfoContainer,
                            )
                            IconButton(onClick = { pendingDeleteGoal = goal }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus target")
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = semantic.income,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Terkumpul: ${Formatters.formatRupiah(goal.currentAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("Target: ${Formatters.formatRupiah(goal.targetAmount)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Sisa: ${Formatters.formatRupiah(remaining)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { contributeTarget = goal }) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah Alokasi")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DebtsReceivablesSection(
    debts: List<DebtReceivableEntity>,
    installments: List<com.example.data.local.DebtInstallmentEntity>,
    onAddDebt: (DebtType, String, Long, Long?, String) -> Unit,
    onRecordInstallment: (DebtReceivableEntity, Long, Long, String) -> Unit,
    onDeleteDebt: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var showAddDialog by remember { mutableStateOf(false) }
    var payingDebt by remember { mutableStateOf<Pair<DebtReceivableEntity, Long>?>(null) }
    var pendingDeleteDebt by remember { mutableStateOf<DebtReceivableEntity?>(null) }

    pendingDeleteDebt?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDebt = null },
            title = { Text("Hapus Catatan ${target.debtType.labelId}?") },
            text = { Text("Catatan ${target.debtType.labelId.lowercase()} dengan '${target.counterpartyName}' beserta seluruh riwayat cicilannya akan dihapus.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteDebt(target.id)
                        pendingDeleteDebt = null
                    },
                ) { Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDebt = null }) { Text("Batal") }
            },
        )
    }

    if (showAddDialog) {
        var type by remember { mutableStateOf(DebtType.DEBT) }
        var party by remember { mutableStateOf("") }
        var principalText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Catat Utang / Piutang", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = type == DebtType.DEBT,
                            onClick = { type = DebtType.DEBT },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Utang (Kewajiban)") }
                        SegmentedButton(
                            selected = type == DebtType.RECEIVABLE,
                            onClick = { type = DebtType.RECEIVABLE },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Piutang (Tagihan)") }
                    }
                    OutlinedTextField(
                        value = party,
                        onValueChange = {
                            party = it
                            errorText = null
                        },
                        label = { Text("Nama Pihak Terkait") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    RupiahOutlinedTextField(
                        digitsValue = principalText,
                        onDigitsChange = {
                            principalText = it
                            errorText = null
                        },
                        label = "Nominal Pokok (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan / Keterangan") }, modifier = Modifier.fillMaxWidth())
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = Formatters.parseRupiahDigits(principalText) ?: 0L
                        when {
                            party.isBlank() -> errorText = "Nama pihak terkait wajib diisi."
                            amt <= 0L -> errorText = "Nominal pokok harus lebih besar dari Rp0."
                            else -> {
                                onAddDebt(type, party, amt, System.currentTimeMillis() + 30L * 86_400_000L, notes)
                                showAddDialog = false
                            }
                        }
                    },
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } },
        )
    }

    payingDebt?.let { (debt, paidSoFar) ->
        var amtText by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { payingDebt = null },
            title = { Text("Catat Cicilan ${debt.debtType.labelId}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pihak: ${debt.counterpartyName} • Sisa: ${Formatters.formatRupiah((debt.principalAmount - paidSoFar).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    RupiahOutlinedTextField(
                        digitsValue = amtText,
                        onDigitsChange = {
                            amtText = it
                            errorText = null
                        },
                        label = "Nominal Cicilan (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan (Opsional)") }, modifier = Modifier.fillMaxWidth())
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = Formatters.parseRupiahDigits(amtText) ?: 0L
                        if (amt <= 0L) {
                            errorText = "Nominal cicilan harus lebih besar dari Rp0."
                        } else {
                            onRecordInstallment(debt, paidSoFar, amt, note)
                            payingDebt = null
                        }
                    },
                ) { Text("Simpan Cicilan") }
            },
            dismissButton = { TextButton(onClick = { payingDebt = null }) { Text("Batal") } },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Explicit separation notice (PRD 10.3)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = semantic.infoContainer), shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = semantic.onInfoContainer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Pencatatan utang/piutang dipisahkan dari pemasukan & pengeluaran konsumsi utama agar pinjaman dan cicilan pokok tidak terhitung ganda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onInfoContainer,
                    )
                }
            }
        }

        item {
            Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tambah Catatan Utang / Piutang")
            }
        }

        if (debts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Handshake,
                    title = "Belum ada catatan utang atau piutang",
                    description = "Pantau kewajiban dan tagihan Anda lengkap dengan riwayat cicilan dan status pelunasan.",
                )
            }
        } else {
            items(debts, key = { it.id }) { debt ->
                val debtPayments = installments.filter { it.debtId == debt.id }
                val paid = debtPayments.sumOf { it.amount }
                val remaining = (debt.principalAmount - paid).coerceAtLeast(0L)
                val isDebt = debt.debtType == DebtType.DEBT

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(debt.counterpartyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Dicatat ${Formatters.formatDate(debt.recordDateMillis)}" +
                                        (debt.dueDateMillis?.let { " • Jatuh tempo ${Formatters.formatDate(it)}" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SemanticBadge(
                                text = if (debt.isSettled) "Lunas" else debt.debtType.labelId,
                                containerColor = when {
                                    debt.isSettled -> semantic.incomeContainer
                                    isDebt -> semantic.expenseContainer
                                    else -> semantic.infoContainer
                                },
                                contentColor = when {
                                    debt.isSettled -> semantic.onIncomeContainer
                                    isDebt -> semantic.onExpenseContainer
                                    else -> semantic.onInfoContainer
                                },
                            )
                            IconButton(onClick = { pendingDeleteDebt = debt }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus utang/piutang")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pokok: ${Formatters.formatRupiah(debt.principalAmount)}", style = MaterialTheme.typography.bodySmall)
                            Text("Terbayar: ${Formatters.formatRupiah(paid)}", style = MaterialTheme.typography.bodySmall, color = semantic.income)
                            Text("Sisa: ${Formatters.formatRupiah(remaining)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }

                        if (!debt.isSettled) {
                            OutlinedButton(onClick = { payingDebt = debt to paid }) {
                                Text(if (isDebt) "Catat Pembayaran Cicilan" else "Catat Penerimaan Pelunasan")
                            }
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
private fun RecurringAndCalendarSection(
    recurring: List<RecurringTransactionEntity>,
    debts: List<DebtReceivableEntity>,
    installments: List<com.example.data.local.DebtInstallmentEntity>,
    categories: List<CategoryEntity>,
    onSaveRecurring: (RecurringTransactionEntity) -> Unit,
    onConfirmRecurring: (RecurringTransactionEntity) -> Unit,
    onSkipRecurring: (RecurringTransactionEntity) -> Unit,
    onDeleteRecurring: (String) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteRecurring by remember { mutableStateOf<RecurringTransactionEntity?>(null) }

    pendingDeleteRecurring?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRecurring = null },
            title = { Text("Hapus Jadwal Berulang?") },
            text = { Text("Jadwal '${target.description}' (${Formatters.formatRupiah(target.amount)}) akan dihapus. Transaksi yang sudah terkonfirmasi sebelumnya tidak ikut terhapus.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRecurring(target.id)
                        pendingDeleteRecurring = null
                    },
                ) { Text("Hapus", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecurring = null }) { Text("Batal") }
            },
        )
    }

    if (showAddDialog) {
        var type by remember { mutableStateOf(TransactionType.EXPENSE) }
        var desc by remember { mutableStateOf("") }
        var amtText by remember { mutableStateOf("") }
        var freq by remember { mutableStateOf(RecurringFrequency.MONTHLY) }
        var errorText by remember { mutableStateOf<String?>(null) }
        val activeCats = remember(categories, type) {
            categories.filter { it.isActive && it.transactionType == type }
        }
        var selectedCat by remember(type, categories) { mutableStateOf(activeCats.firstOrNull()) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Jadwal Transaksi Berulang", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = type == TransactionType.EXPENSE,
                            onClick = { type = TransactionType.EXPENSE },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Pengeluaran") }
                        SegmentedButton(
                            selected = type == TransactionType.INCOME,
                            onClick = { type = TransactionType.INCOME },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Pemasukan") }
                    }
                    OutlinedTextField(
                        value = desc,
                        onValueChange = {
                            desc = it
                            errorText = null
                        },
                        label = { Text("Nama Jadwal (mis. Sewa / Gaji)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    RupiahOutlinedTextField(
                        digitsValue = amtText,
                        onDigitsChange = {
                            amtText = it
                            errorText = null
                        },
                        label = "Nominal (Rp)",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (activeCats.isNotEmpty()) {
                        Text(
                            text = "Kategori ${type.labelId}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            activeCats.forEach { cat ->
                                FilterChip(
                                    selected = selectedCat?.id == cat.id,
                                    onClick = { selectedCat = cat },
                                    label = { Text(cat.name) },
                                )
                            }
                        }
                    }
                    Text(
                        text = "Frekuensi",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        RecurringFrequency.entries.forEach { f ->
                            FilterChip(
                                selected = freq == f,
                                onClick = { freq = f },
                                label = { Text(f.labelId) },
                            )
                        }
                    }
                    if (errorText != null) {
                        Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = Formatters.parseRupiahDigits(amtText) ?: 0L
                        when {
                            desc.isBlank() -> errorText = "Nama jadwal wajib diisi."
                            amt <= 0L -> errorText = "Nominal harus lebih besar dari Rp0."
                            else -> {
                                onSaveRecurring(
                                    RecurringTransactionEntity(
                                        type = type.name,
                                        amount = amt,
                                        categoryId = selectedCat?.id,
                                        categoryNameSnapshot = selectedCat?.name ?: "Lainnya",
                                        description = desc.trim(),
                                        frequency = freq.name,
                                        nextDueDateMillis = System.currentTimeMillis(),
                                    ),
                                )
                                showAddDialog = false
                            }
                        }
                    },
                ) { Text("Simpan Jadwal") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Batal") } },
        )
    }

    val paidByDebtId = remember(installments) {
        installments.groupBy { it.debtId }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Explicit PRD 11.2 & 11.3 notice
        item {
            Card(colors = CardDefaults.cardColors(containerColor = semantic.warningContainer), shape = RoundedCornerShape(14.dp)) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = semantic.onWarningContainer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Item berstatus TERJADWAL belum memengaruhi saldo. Tekan 'Konfirmasi Terjadi' saat transaksi benar-benar terjadi agar masuk ke buku kas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onWarningContainer,
                    )
                }
            }
        }

        item {
            Button(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buat Jadwal Berulang")
            }
        }

        if (recurring.isEmpty() && debts.none { !it.isSettled && it.dueDateMillis != null }) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Repeat,
                    title = "Kalender keuangan masih kosong",
                    description = "Tambahkan jadwal gaji rutin, tagihan listrik, atau langganan agar selalu terpantau dengan status terjadwal.",
                )
            }
        } else {
            items(recurring, key = { it.id }) { item ->
                val isInc = item.transactionType == TransactionType.INCOME
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${item.recurringFrequency.labelId} • Jadwal berikut: ${Formatters.formatDate(item.nextDueDateMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            SemanticBadge(
                                text = "TERJADWAL",
                                containerColor = semantic.warningContainer,
                                contentColor = semantic.onWarningContainer,
                            )
                            IconButton(onClick = { pendingDeleteRecurring = item }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus jadwal")
                            }
                        }

                        Text(
                            text = Formatters.formatSignedRupiah(item.amount, isInc) + " (${item.categoryNameSnapshot})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isInc) semantic.income else semantic.expense,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onConfirmRecurring(item) }) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Konfirmasi Terjadi")
                            }
                            OutlinedButton(onClick = { onSkipRecurring(item) }) {
                                Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Lewati")
                            }
                        }
                    }
                }
            }

            // Also display upcoming unpaid debt/receivable due dates on the Financial Calendar (PRD 11.3)
            val upcomingDebts = debts.filter { !it.isSettled && it.dueDateMillis != null }
            if (upcomingDebts.isNotEmpty()) {
                item {
                    Text(
                        text = "Jatuh Tempo Utang / Piutang",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(upcomingDebts, key = { "cal_debt_${it.id}" }) { debt ->
                    val paid = paidByDebtId[debt.id] ?: 0L
                    val remaining = (debt.principalAmount - paid).coerceAtLeast(0L)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                                Text("${debt.debtType.labelId}: ${debt.counterpartyName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Jatuh tempo ${Formatters.formatDate(debt.dueDateMillis!!)} • Sisa ${Formatters.formatRupiah(remaining)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SemanticBadge(
                                text = "Pengingat",
                                containerColor = semantic.infoContainer,
                                contentColor = semantic.onInfoContainer,
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
