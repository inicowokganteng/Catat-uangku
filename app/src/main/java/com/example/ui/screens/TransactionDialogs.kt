package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import kotlin.math.abs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.ai.SmartInputDraft
import com.example.data.local.CategoryEntity
import com.example.data.local.InputMethod
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import com.example.ui.components.RupiahOutlinedTextField
import com.example.ui.theme.CatatTheme
import com.example.ui.viewmodel.SmartInputUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormDialog(
    initialType: TransactionType,
    existingTransaction: TransactionEntity? = null,
    smartDraft: SmartInputDraft? = null,
    categories: List<CategoryEntity>,
    findDuplicates: (TransactionType, Long, Long, String, String?) -> List<TransactionEntity>,
    onDismiss: () -> Unit,
    onSaveNew: (TransactionType, Long, CategoryEntity?, String, Long, String, String, String?, InputMethod) -> Unit,
    onSaveEdit: (TransactionEntity) -> Unit,
) {
    val context = LocalContext.current
    val semantic = CatatTheme.semantic

    var type by remember {
        mutableStateOf(
            existingTransaction?.transactionType
                ?: smartDraft?.type
                ?: initialType,
        )
    }
    var amountText by remember {
        mutableStateOf(
            when {
                existingTransaction != null -> existingTransaction.amount.toString()
                smartDraft != null && smartDraft.amount > 0L -> smartDraft.amount.toString()
                else -> ""
            },
        )
    }
    var description by remember {
        mutableStateOf(existingTransaction?.description ?: smartDraft?.description ?: "")
    }
    var notes by remember {
        mutableStateOf(existingTransaction?.notes ?: smartDraft?.notes ?: "")
    }
    var dateMillis by remember {
        mutableLongStateOf(
            existingTransaction?.dateMillis ?: smartDraft?.dateMillis ?: System.currentTimeMillis(),
        )
    }
    var attachmentUri by remember {
        mutableStateOf(existingTransaction?.attachmentUri ?: smartDraft?.attachmentUri)
    }

    val activeForType = remember(categories, type) {
        categories.filter { it.isActive && it.transactionType == type }
    }

    var selectedCategory by remember(type) {
        mutableStateOf(
            when {
                existingTransaction != null && existingTransaction.transactionType == type -> {
                    // Keep null if existing category was archived so its snapshot is preserved unless user picks a new category
                    activeForType.firstOrNull { it.id == existingTransaction.categoryId }
                        ?: activeForType.firstOrNull { it.name.equals(existingTransaction.categoryNameSnapshot, ignoreCase = true) }
                }
                smartDraft != null && smartDraft.type == type -> {
                    activeForType.firstOrNull { it.name.equals(smartDraft.categoryName, ignoreCase = true) }
                        ?: activeForType.firstOrNull()
                }
                else -> activeForType.firstOrNull()
            },
        )
    }

    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingDuplicateMatches by remember { mutableStateOf<List<TransactionEntity>>(emptyList()) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            attachmentUri = uri.toString()
        }
    }

    fun performCommit() {
        val parsedAmount = Formatters.parseRupiahDigits(amountText) ?: 0L
        if (parsedAmount <= 0L) {
            errorText = "Nominal harus lebih besar dari Rp0."
            return
        }
        val preserveArchivedExisting = existingTransaction != null && existingTransaction.transactionType == type
        val catName = selectedCategory?.name
            ?: existingTransaction?.takeIf { preserveArchivedExisting }?.categoryNameSnapshot
            ?: smartDraft?.takeIf { it.type == type }?.categoryName
            ?: "Lainnya"
        if (existingTransaction != null) {
            onSaveEdit(
                existingTransaction.copy(
                    type = type.name,
                    amount = parsedAmount,
                    categoryId = selectedCategory?.id ?: if (preserveArchivedExisting) existingTransaction.categoryId else null,
                    categoryNameSnapshot = catName,
                    dateMillis = dateMillis,
                    description = description.trim().ifBlank { catName },
                    notes = notes.trim(),
                    attachmentUri = attachmentUri,
                ),
            )
        } else {
            onSaveNew(
                type,
                parsedAmount,
                selectedCategory,
                catName,
                dateMillis,
                description.trim().ifBlank { catName },
                notes.trim(),
                attachmentUri,
                smartDraft?.inputMethod ?: InputMethod.MANUAL,
            )
        }
        onDismiss()
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.localMillisToUtcDatePickerMillis(dateMillis),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMillis ->
                            dateMillis = Formatters.utcDatePickerMillisToLocalNoon(utcMillis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pendingDuplicateMatches.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDuplicateMatches = emptyList() },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = semantic.warning) },
            title = { Text("Terdeteksi Potensi Duplikasi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sudah ada transaksi serupa pada tanggal & nominal yang sama:")
                    pendingDuplicateMatches.take(2).forEach { match ->
                        Text(
                            text = "• ${match.description} (${Formatters.formatRupiah(match.amount)} • ${Formatters.formatDate(match.dateMillis)})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text("Transaksi lama tidak akan dihapus. Tetap simpan transaksi baru ini?")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDuplicateMatches = emptyList()
                        performCommit()
                    },
                ) {
                    Text("Tetap Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicateMatches = emptyList() }) {
                    Text("Periksa Lagi")
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    existingTransaction != null -> "Edit Transaksi"
                    smartDraft != null -> "Pratinjau & Konfirmasi Smart Input"
                    else -> "Tambah Transaksi"
                },
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (smartDraft != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (smartDraft.isReadable) semantic.infoContainer else semantic.warningContainer,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = smartDraft.warningMessage
                                ?: "Periksa kembali nominal, tanggal, dan kategori hasil Smart Input (${smartDraft.inputMethod.labelId}) sebelum disimpan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (smartDraft.isReadable) semantic.onInfoContainer else semantic.onWarningContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                // Type Segmented Selector
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = type == TransactionType.EXPENSE,
                        onClick = { type = TransactionType.EXPENSE },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("tx_type_expense"),
                    ) {
                        Text("Pengeluaran")
                    }
                    SegmentedButton(
                        selected = type == TransactionType.INCOME,
                        onClick = { type = TransactionType.INCOME },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("tx_type_income"),
                    ) {
                        Text("Pemasukan")
                    }
                }

                // Amount Input (live 3-digit dot formatting with movable cursor)
                RupiahOutlinedTextField(
                    digitsValue = amountText,
                    onDigitsChange = { digits ->
                        amountText = digits
                        errorText = null
                    },
                    label = "Nominal (Rupiah)",
                    supportingText = {
                        val previewVal = Formatters.parseRupiahDigits(amountText)
                        if (previewVal != null && previewVal > 0L) {
                            Text("Terbaca: ${Formatters.formatRupiah(previewVal)}")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_amount_input"),
                )

                // Description Input
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi / Nama Transaksi") },
                    placeholder = { Text(if (type == TransactionType.INCOME) "Contoh: Gaji bulanan" else "Contoh: Makan siang") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_description_input"),
                )

                // Category Chips (Strictly separated by type per PRD 4.3)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Kategori ${type.labelId}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (existingTransaction != null && existingTransaction.transactionType == type && selectedCategory == null) {
                        Text(
                            text = "Kategori lama (arsip): ${existingTransaction.categoryNameSnapshot} — tetap dipertahankan kecuali Anda memilih kategori baru.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        activeForType.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory?.id == cat.id,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.name) },
                            )
                        }
                    }
                }

                // Date Picker Row
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_date_picker_button"),
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tanggal: ${Formatters.formatDate(dateMillis)}")
                }

                // Optional Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan Tambahan (Opsional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Optional Receipt Attachment via Android Photo Picker (Zero storage permission)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (attachmentUri == null) "Lampirkan Struk" else "Ganti Foto Struk")
                    }
                    if (attachmentUri != null) {
                        TextButton(onClick = { attachmentUri = null }) {
                            Text("Hapus Foto")
                        }
                    }
                }

                if (attachmentUri != null) {
                    AsyncImage(
                        model = Uri.parse(attachmentUri),
                        contentDescription = "Lampiran bukti transaksi",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedAmount = Formatters.parseRupiahDigits(amountText) ?: 0L
                    if (parsedAmount <= 0L) {
                        errorText = "Nominal harus lebih besar dari Rp0."
                        return@Button
                    }
                    val descFinal = description.trim().ifBlank { selectedCategory?.name ?: "Lainnya" }
                    val matches = findDuplicates(type, parsedAmount, dateMillis, descFinal, existingTransaction?.id)
                    if (matches.isNotEmpty()) {
                        pendingDuplicateMatches = matches
                    } else {
                        performCommit()
                    }
                },
                modifier = Modifier.testTag("tx_save_button"),
            ) {
                Text(if (existingTransaction != null) "Simpan Perubahan" else "Konfirmasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningBalanceDialog(
    periodKey: String,
    currentAmount: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var inputText by remember {
        mutableStateOf(if (currentAmount == 0L) "" else abs(currentAmount).toString())
    }
    var isNegative by remember { mutableStateOf(currentAmount < 0L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Saldo Awal", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Periode ${Formatters.formatPeriodLabel(periodKey)}. Saldo awal dicatat sebagai input manual (bukan pemasukan) dan tidak mengubah histori bulan sebelumnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isNegative,
                        onClick = { isNegative = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("opening_balance_positive"),
                    ) {
                        Text("Positif (+)")
                    }
                    SegmentedButton(
                        selected = isNegative,
                        onClick = { isNegative = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("opening_balance_negative"),
                    ) {
                        Text("Negatif (−)")
                    }
                }
                RupiahOutlinedTextField(
                    digitsValue = inputText,
                    onDigitsChange = { inputText = it },
                    label = "Nominal Saldo Awal (Rp)",
                    prefixText = if (isNegative) "-Rp " else "Rp ",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opening_balance_input"),
                )
                val rawVal = Formatters.parseRupiahDigits(inputText) ?: 0L
                val preview = if (isNegative && rawVal > 0L) -rawVal else rawVal
                Text(
                    text = "Pratinjau: ${Formatters.formatRupiah(preview)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rawVal = Formatters.parseRupiahDigits(inputText) ?: 0L
                    val value = if (isNegative && rawVal > 0L) -rawVal else rawVal
                    onConfirm(value)
                    onDismiss()
                },
                modifier = Modifier.testTag("opening_balance_save_button"),
            ) {
                Text("Simpan Saldo Awal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartInputModal(
    smartInputState: SmartInputUiState,
    initialPrompt: String = "",
    onDismiss: () -> Unit,
    onSubmitText: (String, InputMethod) -> Unit,
    onSubmitReceiptUri: (Uri) -> Unit,
    onResetError: () -> Unit,
    onRefreshAiSession: () -> Unit = {},
) {
    val context = LocalContext.current
    val semantic = CatatTheme.semantic
    var textInput by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var capturedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    val isParsing = smartInputState is SmartInputUiState.Parsing

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            voiceNotice = null
            onSubmitReceiptUri(uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = capturedPhotoUri
        if (success && uri != null) {
            voiceNotice = null
            onSubmitReceiptUri(uri)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                textInput = spoken
                onSubmitText(spoken, InputMethod.VOICE)
            }
        }
    }

    val examplePrompts = remember {
        listOf("Makan siang 25 ribu", "Bayar listrik 350rb", "Gaji 3 juta tgl 25")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 440.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Input Transaksi",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Teks alami, foto struk, atau suara",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text(
                    text = "Ketik bebas, ucapkan transaksi, atau pindai foto struk. Hasil AI selalu melalui pratinjau konfirmasi sebelum disimpan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Natural text input
                OutlinedTextField(
                    value = textInput,
                    onValueChange = {
                        textInput = it
                        voiceNotice = null
                        if (smartInputState is SmartInputUiState.Error) onResetError()
                    },
                    label = { Text("Ketik transaksi alami") },
                    placeholder = { Text("Misal: makan siang 25 ribu / gaji 3 juta tgl 25") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !isParsing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_input_text_field"),
                )

                // Quick example chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Contoh cepat:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        examplePrompts.forEach { sample ->
                            AssistChip(
                                onClick = {
                                    textInput = sample
                                    voiceNotice = null
                                    if (smartInputState is SmartInputUiState.Error) onResetError()
                                },
                                enabled = !isParsing,
                                label = { Text(sample, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                // Alternative input modes: Galeri, Kamera, Suara (vertical icon-over-label tiles so text never truncates)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Atau pindai & ucapkan:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SmartInputMethodTile(
                            icon = Icons.Filled.PhotoLibrary,
                            label = "Galeri",
                            contentDescription = "Pilih foto struk dari galeri",
                            iconBg = semantic.infoContainer,
                            iconTint = semantic.onInfoContainer,
                            enabled = !isParsing,
                            onClick = {
                                galleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_input_gallery_button"),
                        )

                        SmartInputMethodTile(
                            icon = Icons.Filled.CameraAlt,
                            label = "Kamera",
                            contentDescription = "Ambil foto struk dengan kamera",
                            iconBg = semantic.incomeContainer,
                            iconTint = semantic.onIncomeContainer,
                            enabled = !isParsing,
                            onClick = {
                                val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
                                val file = File(dir, "struk_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                capturedPhotoUri = uri
                                runCatching { cameraLauncher.launch(uri) }
                                    .onFailure { voiceNotice = "Kamera tidak tersedia pada perangkat ini." }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_input_camera_button"),
                        )

                        SmartInputMethodTile(
                            icon = Icons.Filled.Mic,
                            label = "Suara",
                            contentDescription = "Input transaksi dengan suara",
                            iconBg = semantic.warningContainer,
                            iconTint = semantic.onWarningContainer,
                            enabled = !isParsing,
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                    )
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Sebutkan transaksi Anda...")
                                }
                                runCatching { speechLauncher.launch(intent) }
                                    .onFailure {
                                        voiceNotice = "Layanan pengenalan suara belum tersedia di perangkat ini; silakan ketik di kolom teks."
                                    }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smart_input_voice_button"),
                        )
                    }
                }

                // Live parsing / error feedback
                when (smartInputState) {
                    is SmartInputUiState.Parsing -> {
                        Surface(
                            color = semantic.infoContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = semantic.onInfoContainer,
                                )
                                Text(
                                    text = smartInputState.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = semantic.onInfoContainer,
                                )
                            }
                        }
                    }

                    is SmartInputUiState.Error -> {
                        Surface(
                            color = semantic.expenseContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = smartInputState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onExpenseContainer,
                                )
                                if (smartInputState.isAppCheckError) {
                                    TextButton(
                                        onClick = onRefreshAiSession,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("refresh_appcheck_smart_input_button"),
                                    ) {
                                        Text(
                                            text = "Segarkan Sesi AI",
                                            color = semantic.onExpenseContainer,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> Unit
                }

                if (voiceNotice != null) {
                    Surface(
                        color = semantic.expenseContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = voiceNotice!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onExpenseContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Tutup")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = textInput.isNotBlank() && !isParsing,
                        onClick = { onSubmitText(textInput, InputMethod.TEXT) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_input_parse_button"),
                    ) {
                        Text("Proses ke Pratinjau", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartInputMethodTile(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    iconBg: Color,
    iconTint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 82.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
