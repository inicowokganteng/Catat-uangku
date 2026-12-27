package com.example.ui.screens

import android.net.Uri
import com.example.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AuditHistoryEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.LightAiModelOption
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import com.example.ui.components.AvailableAvatarKeys
import com.example.ui.components.IllustratedAvatarPresets
import com.example.ui.components.SemanticBadge
import com.example.ui.components.UserAvatarBadge
import com.example.ui.components.avatarIconFor
import com.example.ui.theme.CatatTheme
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.VisualStyle
import com.example.ui.viewmodel.CatatUangkuUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    uiState: CatatUangkuUiState,
    onUpdateProfile: (String, String, Boolean) -> Unit,
    onUpdateVisualStyle: (VisualStyle) -> Unit,
    onPickGalleryAvatar: (Uri) -> Unit,
    onClearGalleryAvatar: () -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdateCompactRupiah: (Boolean) -> Unit,
    onUpdatePin: (String) -> Unit,
    onUpdateAiSettings: (Boolean, LightAiModelOption, Int) -> Unit,
    onUpdateNotificationPrefs: (Boolean, Boolean) -> Unit,
    onAddCategory: (String, TransactionType) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onSetCategoryActive: (CategoryEntity, Boolean) -> Unit,
    onOpenOpeningBalance: () -> Unit,
    onExportPdf: () -> Unit,
    onExportCsvPeriod: () -> Unit,
    onExportCsvAll: () -> Unit,
    onImportCsv: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onRestoreTransaction: (String) -> Unit,
    onPermanentDeleteTransaction: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onLoadPrdTestScenario: () -> Unit,
    onClearPrdTestData: () -> Unit,
    aiDiagnosticLoading: Boolean = false,
    aiDiagnosticStatus: String? = null,
    onRunAiDiagnostic: () -> Unit = {},
    appCheckDebugInfo: com.example.ui.viewmodel.AppCheckDebugInfo = com.example.ui.viewmodel.AppCheckDebugInfo(),
    onSetPersonalDebugToken: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val prefs = uiState.userPreferences
    val semantic = CatatTheme.semantic

    var showProfileDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showTrashDialog by remember { mutableStateOf(false) }
    var showAuditDialog by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker for custom gallery avatar (Google Play Policy compliant)
    val pickAvatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPickGalleryAvatar(uri)
        }
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(prefs.displayName) }
        var avatar by remember { mutableStateOf(prefs.avatarKey) }
        var clearGalleryPhoto by remember(prefs.customAvatarPath) { mutableStateOf(false) }
        val activeCustomPath = if (clearGalleryPhoto) "" else prefs.customAvatarPath

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Ubah Profil & Avatar", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UserAvatarBadge(
                            avatarKey = avatar,
                            customAvatarPath = activeCustomPath,
                            size = 76.dp,
                            contentDescription = "Pratinjau avatar profil",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    clearGalleryPhoto = false
                                    pickAvatarLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.testTag("pick_gallery_avatar_button"),
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dari Galeri")
                            }
                            if (activeCustomPath.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        clearGalleryPhoto = true
                                        onClearGalleryAvatar()
                                    },
                                    modifier = Modifier.testTag("clear_gallery_avatar_button"),
                                ) {
                                    Text("Hapus Foto", color = semantic.expense)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Tampilan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        "Avatar Ilustrasi (Anime & Kawaii)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IllustratedAvatarPresets.forEach { (key, label, drawableRes) ->
                            val selected = activeCustomPath.isBlank() && avatar == key
                            val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
                            Surface(
                                onClick = {
                                    avatar = key
                                    clearGalleryPhoto = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .width(74.dp)
                                    .testTag("avatar_preset_$key"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AsyncImage(
                                        model = drawableRes,
                                        contentDescription = "Avatar $label",
                                        placeholder = previewPainter,
                                        error = previewPainter,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape),
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        "Ikon Klasik",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AvailableAvatarKeys.forEach { (key, label) ->
                            FilterChip(
                                selected = activeCustomPath.isBlank() && avatar == key,
                                onClick = {
                                    avatar = key
                                    clearGalleryPhoto = true
                                },
                                leadingIcon = { Icon(avatarIconFor(key), contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(name, avatar, clearGalleryPhoto)
                        showProfileDialog = false
                    },
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Batal") } },
        )
    }

    if (showCategoriesDialog) {
        CategoryManagerDialog(
            categories = uiState.categories,
            onDismiss = { showCategoriesDialog = false },
            onAdd = onAddCategory,
            onRename = onUpdateCategory,
            onToggleActive = onSetCategoryActive,
        )
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Keamanan PIN Aplikasi", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "PIN disimpan terenkripsi lokal (SHA-256) di perangkat. Catat Uangku tidak pernah meminta PIN atau OTP mobile banking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter(Char::isDigit).take(6); error = null },
                        label = { Text("PIN Baru (4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); error = null },
                        label = { Text("Konfirmasi PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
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
                        if (newPin.length < 4) {
                            error = "PIN minimal 4 digit."
                        } else if (newPin != confirmPin) {
                            error = "Konfirmasi PIN tidak cocok."
                        } else {
                            onUpdatePin(newPin)
                            showPinDialog = false
                        }
                    },
                ) { Text("Aktifkan PIN") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (prefs.isPinEnabled) {
                        TextButton(
                            onClick = {
                                onUpdatePin("")
                                showPinDialog = false
                            },
                        ) { Text("Nonaktifkan", color = semantic.expense) }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text("Batal") }
                }
            },
        )
    }

    if (showTrashDialog) {
        TrashDialog(
            trashed = uiState.trashedTransactions,
            onDismiss = { showTrashDialog = false },
            onRestore = onRestoreTransaction,
            onPermanentDelete = onPermanentDeleteTransaction,
            onEmptyAll = onEmptyTrash,
        )
    }

    if (showAuditDialog) {
        AuditHistoryDialog(
            entries = uiState.auditHistory,
            onDismiss = { showAuditDialog = false },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_settings_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Profile Header Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProfileDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatarBadge(
                        avatarKey = prefs.avatarKey,
                        customAvatarPath = prefs.customAvatarPath,
                        size = 58.dp,
                        contentDescription = "Avatar pengguna ${prefs.displayName}",
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prefs.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Gaya: ${prefs.visualStyle.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Ketuk untuk ubah nama, avatar anime, atau foto galeri",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showProfileDialog = true }, modifier = Modifier.testTag("edit_profile_button")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit profil")
                    }
                }
            }
        }

        // 2. Kategori & Saldo Awal
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Buku Kas & Kategori", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = { showCategoriesDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manage_categories_button"),
                    ) {
                        Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Kelola Kategori (${uiState.categories.count { it.isActive }} Aktif)")
                    }
                    OutlinedButton(
                        onClick = onOpenOpeningBalance,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Atur Saldo Awal ${Formatters.formatPeriodLabel(uiState.selectedPeriodKey)}")
                    }
                }
            }
        }

        // 3. Ekspor PDF, CSV & Backup/Restore JSON (PRD 13, 14, 16.4)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Laporan PDF, CSV & Pencadangan JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (prefs.lastBackupAtMillis > 0L) {
                            "Backup JSON terakhir: ${Formatters.formatDateTimeWithZone(prefs.lastBackupAtMillis)}. Berkas disimpan langsung ke lokasi penyimpanan pilihan Anda."
                        } else {
                            "Belum pernah melakukan backup JSON. Buat salinan cadangan penuh secara berkala agar data aman saat ganti perangkat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onExportPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_pdf_button"),
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ekspor Laporan PDF (Pilih Tanggal)")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExportCsvPeriod, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV Tanggal", maxLines = 1)
                        }
                        OutlinedButton(onClick = onExportCsvAll, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV Semua", maxLines = 1)
                        }
                    }
                    OutlinedButton(onClick = onImportCsv, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Impor Transaksi dari CSV (Pemetaan & Validasi)")
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onBackupJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_json_button"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup JSON")
                        }
                        OutlinedButton(
                            onClick = onRestoreJson,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_json_button"),
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }
        }

        // 4. Pengaturan Model Gemini Ringan & Batas Pemakaian AI (PRD 20.6 & Revisi Pengguna)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Kontrol Gemini AI Ringan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Switch(
                            checked = prefs.aiEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateAiSettings(enabled, prefs.preferredAuditorModel, prefs.aiDailyLimit)
                            },
                        )
                    }
                    Text(
                        text = "Pemakaian hari ini: ${prefs.aiCallsToday} / ${prefs.aiDailyLimit} permintaan. Smart Input & App Assistant selalu memakai Gemini 3.5 Flash-Lite yang paling ringan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Model Utama AI Financial Auditor (ketuk untuk memilih urutan pertama; otomatis failover ke model resmi lain):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    com.example.ai.AiFinancialService.orderedAuditCascade(prefs.preferredAuditorModel).forEachIndexed { idx, option ->
                        val isPreferred = option == prefs.preferredAuditorModel
                        Surface(
                            onClick = {
                                onUpdateAiSettings(prefs.aiEnabled, option, prefs.aiDailyLimit)
                            },
                            color = if (isPreferred) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_model_option_${option.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isPreferred) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPreferred) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(option.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = if (isPreferred) "Utama" else "Cadangan",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (appCheckDebugInfo.supported) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Verifikasi AI untuk APK Debug (App Check)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                if (appCheckDebugInfo.personalModeActive && !appCheckDebugInfo.token.isNullOrBlank()) {
                                    Text(
                                        "Daftarkan token ini sekali saja di Firebase Console > App Check > Apps > " +
                                            "aplikasi Android > ⋮ > Manage debug tokens > Add debug token. " +
                                            "Jangan bagikan token ini ke orang lain.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    androidx.compose.foundation.text.selection.SelectionContainer {
                                        Text(
                                            appCheckDebugInfo.token,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.testTag("appcheck_debug_token_text"),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                                                cm?.setPrimaryClip(
                                                    android.content.ClipData.newPlainText(
                                                        "App Check Debug Token",
                                                        appCheckDebugInfo.token,
                                                    ),
                                                )
                                                android.widget.Toast.makeText(ctx, "Debug Token disalin", android.widget.Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.testTag("copy_appcheck_debug_token_button"),
                                        ) { Text("Salin Token") }
                                        TextButton(onClick = { onSetPersonalDebugToken(false) }) {
                                            Text("Pakai reCAPTCHA")
                                        }
                                    }
                                } else {
                                    Text(
                                        "Mode reCAPTCHA aktif. APK Debug di HP fisik sering ditolak reCAPTCHA " +
                                            "(error \"App Check token is invalid\"). Disarankan memakai Debug Token.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Button(onClick = { onSetPersonalDebugToken(true) }) {
                                        Text("Gunakan Debug Token")
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onRunAiDiagnostic,
                        enabled = !aiDiagnosticLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("check_ai_appcheck_status_button"),
                    ) {
                        Text(
                            text = if (aiDiagnosticLoading) {
                                "Memeriksa Token Firebase App Check..."
                            } else {
                                "Cek Status Keamanan AI (App Check)"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (!aiDiagnosticStatus.isNullOrBlank()) {
                        val isOk = aiDiagnosticStatus.startsWith("OK")
                        Surface(
                            color = if (isOk) semantic.incomeContainer else semantic.expenseContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = aiDiagnosticStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOk) semantic.onIncomeContainer else semantic.onExpenseContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // 5. Tema, Gaya Visual & Keamanan
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Tampilan & Keamanan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Text(
                        "Gaya Tampilan Dashboard (Bisa diganti kapan saja)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VisualStyle.entries.forEach { style ->
                            val selected = prefs.visualStyle == style
                            val thumbRes = when (style) {
                                VisualStyle.EXECUTIVE_NAVY -> R.drawable.img_mascot_executive_male
                                VisualStyle.CARBON_PRO -> R.drawable.img_mascot_carbon_pro
                                VisualStyle.CLASSIC -> null
                                VisualStyle.FINTECH_ANIME -> R.drawable.img_mascot_fintech_anime_1798116835595
                                VisualStyle.COZY_KAWAII -> R.drawable.img_mascot_cozy_kawaii_1798116836778
                            }
                            Surface(
                                onClick = { onUpdateVisualStyle(style) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("visual_style_${style.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (thumbRes != null) {
                                        val previewPainter = if (LocalInspectionMode.current) painterResource(thumbRes) else null
                                        AsyncImage(
                                            model = thumbRes,
                                            contentDescription = "Pratinjau ${style.displayName}",
                                            placeholder = previewPainter,
                                            error = previewPainter,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Dashboard,
                                                contentDescription = "Pratinjau ${style.displayName}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = style.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = style.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    RadioButton(
                                        selected = selected,
                                        onClick = { onUpdateVisualStyle(style) },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Text("Mode Warna", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            ThemePreference.SYSTEM to "Sistem",
                            ThemePreference.LIGHT to "Terang",
                            ThemePreference.DARK to "Gelap",
                        )
                        modes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = prefs.themePreference == mode,
                                onClick = { onUpdateTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                            ) { Text(label) }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Format Rupiah Ringkas di Kartu", style = MaterialTheme.typography.bodyMedium)
                            Text("Contoh: Rp3,7 jt pada ringkasan", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.compactRupiah, onCheckedChange = onUpdateCompactRupiah)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sembunyikan Nominal di Layar Kunci", style = MaterialTheme.typography.bodyMedium)
                            Text("Privasi pengingat jadwal & jatuh tempo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.maskLockScreenNotification,
                            onCheckedChange = { mask -> onUpdateNotificationPrefs(prefs.remindersEnabled, mask) },
                        )
                    }

                    OutlinedButton(
                        onClick = { showPinDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_settings_button"),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (prefs.isPinEnabled) "Ubah / Nonaktifkan PIN Aplikasi (Aktif)" else "Aktifkan Kunci PIN Aplikasi")
                    }
                }
            }
        }

        // 6. Pemulihan (Tempat Sampah) & Riwayat Perubahan (Audit History)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pemulihan & Audit Aktivitas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showTrashDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_trash_button"),
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sampah (${uiState.trashedTransactions.size})")
                        }
                        OutlinedButton(
                            onClick = { showAuditDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_audit_history_button"),
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Audit (${uiState.auditHistory.size})")
                        }
                    }
                }
            }
        }

        // 7. Utilitas Validasi PRD Bagian 5.5 (Terpisah dari data penggunaan normal - PRD 23.2 #7)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Science, contentDescription = null, tint = semantic.warning)
                        Spacer(Modifier.width(8.dp))
                        Text("Data Uji Terisolasi (Skenario PRD 5.5)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Muat skenario uji resmi PRD (Saldo awal Rp1.000.000, Masuk Rp3.500.000, Keluar Rp800.000 -> Saldo akhir Rp3.700.000) dengan label 'Data Uji' yang mudah dibersihkan kapan saja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onLoadPrdTestScenario,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("load_prd_test_data_button"),
                        ) {
                            Text("Muat Data Uji 5.5")
                        }
                        if (uiState.hasTestData) {
                            OutlinedButton(
                                onClick = onClearPrdTestData,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.expense),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_prd_test_data_button"),
                            ) {
                                Text("Bersihkan Uji")
                            }
                        }
                    }
                }
            }
        }

        // 8. Info Aplikasi & Privasi
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = semantic.info, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Catat Uangku v${BuildConfig.VERSION_NAME} • Satu buku kas pribadi offline-first. Tidak terhubung ke mobile banking dan tidak pernah meminta kredensial perbankan Anda.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CategoryManagerDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onAdd: (String, TransactionType) -> Unit,
    onRename: (CategoryEntity) -> Unit,
    onToggleActive: (CategoryEntity, Boolean) -> Unit,
) {
    val semantic = CatatTheme.semantic
    var activeType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var newCatName by remember { mutableStateOf("") }
    var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var editingName by remember { mutableStateOf("") }

    val filtered = categories.filter { it.transactionType == activeType }

    editingCat?.let { target ->
        AlertDialog(
            onDismissRequest = { editingCat = null },
            title = { Text("Ubah Nama Kategori", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Perubahan nama hanya berlaku untuk transaksi baru; riwayat transaksi lama tetap mempertahankan snapshot nama kategori saat dicatat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editingName,
                        onValueChange = { editingName = it },
                        label = { Text("Nama Kategori Baru") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editingName.isNotBlank()) {
                            onRename(target.copy(name = editingName.trim()))
                            editingCat = null
                        }
                    },
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editingCat = null }) { Text("Batal") } },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kelola Kategori", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = activeType == TransactionType.EXPENSE,
                        onClick = { activeType = TransactionType.EXPENSE },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("Pengeluaran") }
                    SegmentedButton(
                        selected = activeType == TransactionType.INCOME,
                        onClick = { activeType = TransactionType.INCOME },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Pemasukan") }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newCatName,
                        onValueChange = { newCatName = it },
                        label = { Text("Kategori baru...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = newCatName.isNotBlank(),
                        onClick = {
                            onAdd(newCatName.trim(), activeType)
                            newCatName = ""
                        },
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah kategori")
                    }
                }

                HorizontalDivider()

                filtered.forEach { cat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cat.isActive) MaterialTheme.colorScheme.onSurface else semantic.neutral,
                            )
                            Text(
                                text = if (cat.isActive) "Aktif" else "Diarsipkan (histori aman)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingCat = cat
                                editingName = cat.name
                            },
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Ubah nama kategori", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onToggleActive(cat, !cat.isActive) }) {
                            Icon(
                                imageVector = if (cat.isActive) Icons.Filled.Archive else Icons.Filled.Unarchive,
                                contentDescription = if (cat.isActive) "Arsipkan kategori" else "Aktifkan kategori",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Selesai") } },
    )
}

@Composable
private fun TrashDialog(
    trashed: List<TransactionEntity>,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit,
    onPermanentDelete: (String) -> Unit,
    onEmptyAll: () -> Unit,
) {
    val semantic = CatatTheme.semantic
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tempat Sampah (${trashed.size})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Transaksi di Tempat Sampah tidak memengaruhi saldo aktif. Pulihkan kapan saja atau hapus permanen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (trashed.isEmpty()) {
                    Text("Tempat Sampah kosong.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    trashed.forEach { tx ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${tx.categoryNameSnapshot} • ${Formatters.formatRupiah(tx.amount)} • ${Formatters.formatDate(tx.dateMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onRestore(tx.id) }) {
                                    Icon(Icons.Filled.Restore, contentDescription = "Pulihkan", tint = semantic.income)
                                }
                                IconButton(onClick = { onPermanentDelete(tx.id) }) {
                                    Icon(Icons.Filled.DeleteForever, contentDescription = "Hapus permanen", tint = semantic.expense)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Tutup") } },
        dismissButton = {
            if (trashed.isNotEmpty()) {
                TextButton(onClick = onEmptyAll) {
                    Text("Kosongkan Semua", color = semantic.expense)
                }
            }
        },
    )
}

@Composable
private fun AuditHistoryDialog(
    entries: List<AuditHistoryEntity>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Riwayat Perubahan (Audit)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (entries.isEmpty()) {
                    Text("Belum ada riwayat perubahan yang tercatat.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    entries.take(40).forEach { entry ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    SemanticBadge(
                                        text = "${entry.entityType} • ${entry.actionType}",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        Formatters.formatDate(entry.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (entry.summaryBefore.isNotBlank()) {
                                    Text("Sebelum: ${entry.summaryBefore}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (entry.summaryAfter.isNotBlank()) {
                                    Text("Sesudah: ${entry.summaryAfter}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Tutup") } },
    )
}
