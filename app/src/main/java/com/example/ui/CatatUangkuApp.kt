package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.CsvRawTable
import com.example.data.export.JsonBackupPreview
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CsvImportDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.JsonRestorePreviewDialog
import com.example.ui.screens.OpeningBalanceDialog
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.SmartInputModal
import com.example.ui.screens.TransactionFormDialog
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.CatatUangkuTheme
import com.example.ui.viewmodel.CatatUangkuViewModel
import com.example.ui.viewmodel.SmartInputUiState

enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TRANSACTIONS("transaksi", "Transaksi", Icons.AutoMirrored.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    ANALYTICS("analisis", "Analisis", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    ASSISTANT("asisten", "Asisten AI", Icons.Filled.SupportAgent, Icons.Outlined.SupportAgent),
    PROFILE("profil", "Profil", Icons.Filled.Person, Icons.Outlined.Person),
}

@Composable
fun CatatUangkuApp(viewModel: CatatUangkuViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val aiAuditState by viewModel.aiAuditState.collectAsStateWithLifecycle()
    val auditFollowUpText by viewModel.auditFollowUpText.collectAsStateWithLifecycle()
    val auditFollowUpLoading by viewModel.auditFollowUpLoading.collectAsStateWithLifecycle()
    val smartInputState by viewModel.smartInputState.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val pinUnlocked by viewModel.pinUnlocked.collectAsStateWithLifecycle()
    val aiDiagnosticLoading by viewModel.aiDiagnosticLoading.collectAsStateWithLifecycle()
    val aiDiagnosticStatus by viewModel.aiDiagnosticStatus.collectAsStateWithLifecycle()
    val appCheckDebugInfo by viewModel.appCheckDebugInfo.collectAsStateWithLifecycle()

    CatatUangkuTheme(
        themePreference = uiState.userPreferences.themePreference,
        visualStyle = uiState.userPreferences.visualStyle,
    ) {
        if (!uiState.isLoaded) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            return@CatatUangkuTheme
        }

        if (uiState.userPreferences.isPinEnabled && !pinUnlocked) {
            PinLockScreen(
                displayName = uiState.userPreferences.displayName,
                onVerifyPin = { viewModel.unlockWithPin(it) },
            )
            return@CatatUangkuTheme
        }

        var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
        val snackbarHostState = remember { SnackbarHostState() }

        // Global Dialog states
        var showTxForm by remember { mutableStateOf(false) }
        var txFormInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }
        var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
        var showOpeningBalanceDialog by remember { mutableStateOf(false) }
        var showSmartInputModal by remember { mutableStateOf(false) }
        var smartInputInitialPrompt by remember { mutableStateOf("") }
        var pendingCsvTable by remember { mutableStateOf<CsvRawTable?>(null) }
        var pendingJsonRestore by remember { mutableStateOf<JsonBackupPreview?>(null) }
        var pendingCsvExportAll by remember { mutableStateOf(false) }
        var pendingExportDialogFormat by remember { mutableStateOf<com.example.ui.viewmodel.ExportFormat?>(null) }
        var pendingExportRange by remember { mutableStateOf<com.example.ui.viewmodel.ExportDateRange?>(null) }

        // BackHandler on secondary tabs returns cleanly to Dashboard
        BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
            currentTab = AppTab.DASHBOARD
        }

        LaunchedEffect(snackbarMessage) {
            snackbarMessage?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.consumeSnackbar()
            }
        }

        // SAF Launchers (Zero broad storage permissions - Google Play Policy compliant, all I/O on Dispatchers.IO)
        val createPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/pdf"),
        ) { uri ->
            if (uri != null) {
                viewModel.exportPdfToUri(uri, pendingExportRange)
            }
        }

        val createCsvLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            if (uri != null) {
                viewModel.exportCsvToUri(uri, pendingCsvExportAll, pendingExportRange)
            }
        }

        val openCsvLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.readCsvFromUri(uri) { parsed ->
                    pendingCsvTable = parsed
                }
            }
        }

        val createJsonBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                viewModel.exportJsonBackupToUri(uri, pendingExportRange)
            }
        }

        val openJsonRestoreLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.readJsonBackupFromUri(uri) { preview ->
                    pendingJsonRestore = preview
                }
            }
        }

        pendingExportDialogFormat?.let { format ->
            com.example.ui.screens.ExportDateRangeDialog(
                format = format,
                selectedPeriodKey = uiState.selectedPeriodKey,
                activeTransactions = uiState.activeTransactions,
                onDismiss = { pendingExportDialogFormat = null },
                onConfirm = { chosenRange ->
                    pendingExportRange = chosenRange
                    pendingExportDialogFormat = null
                    when (format) {
                        com.example.ui.viewmodel.ExportFormat.PDF -> {
                            createPdfLauncher.launch("Laporan_CatatUangku_${chosenRange.fileTag}.pdf")
                        }
                        com.example.ui.viewmodel.ExportFormat.CSV -> {
                            pendingCsvExportAll = chosenRange.startMillis == null && chosenRange.endMillis == null
                            createCsvLauncher.launch("CatatUangku_${chosenRange.fileTag}.csv")
                        }
                        com.example.ui.viewmodel.ExportFormat.JSON -> {
                            createJsonBackupLauncher.launch("CatatUangku_Backup_${chosenRange.fileTag}.json")
                        }
                    }
                },
            )
        }

        // Smart Input Preview transitions automatically to editable TransactionFormDialog (PRD 12.5)
        val activeSmartPreview = smartInputState as? SmartInputUiState.Preview
        if (activeSmartPreview != null) {
            TransactionFormDialog(
                initialType = activeSmartPreview.draft.type,
                smartDraft = activeSmartPreview.draft,
                categories = uiState.categories,
                findDuplicates = { t, a, d, desc, excl -> viewModel.findPotentialDuplicates(t, a, d, desc, excl) },
                onDismiss = {
                    viewModel.resetSmartInput()
                    showSmartInputModal = false
                },
                onSaveNew = { type, amount, cat, fallbackCat, date, desc, notes, attach, method ->
                    viewModel.addTransaction(type, amount, cat, fallbackCat, date, desc, notes, attach, method)
                    viewModel.resetSmartInput()
                    showSmartInputModal = false
                },
                onSaveEdit = {},
            )
        } else if (showSmartInputModal) {
            SmartInputModal(
                smartInputState = smartInputState,
                initialPrompt = smartInputInitialPrompt,
                onDismiss = {
                    viewModel.resetSmartInput()
                    showSmartInputModal = false
                    smartInputInitialPrompt = ""
                },
                onSubmitText = { text, method -> viewModel.parseSmartText(text, method) },
                onSubmitReceiptUri = { uri -> viewModel.parseReceiptFromUri(uri) },
                onResetError = { viewModel.resetSmartInput() },
                onRefreshAiSession = { viewModel.refreshAiSessionForSmartInput() },
            )
        }

        if (showTxForm || editingTx != null) {
            TransactionFormDialog(
                initialType = txFormInitialType,
                existingTransaction = editingTx,
                categories = uiState.categories,
                findDuplicates = { t, a, d, desc, excl -> viewModel.findPotentialDuplicates(t, a, d, desc, excl) },
                onDismiss = {
                    showTxForm = false
                    editingTx = null
                },
                onSaveNew = { type, amount, cat, fallbackCat, date, desc, notes, attach, method ->
                    viewModel.addTransaction(type, amount, cat, fallbackCat, date, desc, notes, attach, method)
                },
                onSaveEdit = { updated -> viewModel.updateTransaction(updated) },
            )
        }

        if (showOpeningBalanceDialog) {
            OpeningBalanceDialog(
                periodKey = uiState.selectedPeriodKey,
                currentAmount = uiState.periodSummary.openingBalance,
                onDismiss = { showOpeningBalanceDialog = false },
                onConfirm = { amount ->
                    viewModel.setOpeningBalance(amount, OpeningBalanceSource.MANUAL)
                },
            )
        }

        pendingCsvTable?.let { table ->
            CsvImportDialog(
                rawTable = table,
                categories = uiState.categories,
                existingTransactions = uiState.activeTransactions,
                onDismiss = { pendingCsvTable = null },
                onConfirmImport = { validList, skippedCount ->
                    viewModel.commitCsvImport(validList, skippedCount)
                },
            )
        }

        pendingJsonRestore?.let { preview ->
            JsonRestorePreviewDialog(
                preview = preview,
                onDismiss = { pendingJsonRestore = null },
                onRestore = { replace -> viewModel.restoreJsonBackup(preview, replace) },
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 720.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                floatingActionButton = {
                    if (currentTab == AppTab.DASHBOARD || currentTab == AppTab.TRANSACTIONS) {
                        FloatingActionButton(
                            onClick = {
                                txFormInitialType = TransactionType.EXPENSE
                                editingTx = null
                                showTxForm = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_transaction"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Tambah transaksi baru")
                        }
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavRail) {
                        NavigationRail {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_tab_${tab.route}"),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 860.dp),
                        ) {
                            when (currentTab) {
                                AppTab.DASHBOARD -> DashboardScreen(
                                    uiState = uiState,
                                    onPreviousPeriod = { viewModel.goToPreviousPeriod() },
                                    onNextPeriod = { viewModel.goToNextPeriod() },
                                    onSelectPeriod = { viewModel.selectPeriod(it) },
                                    onOpenOpeningBalance = { showOpeningBalanceDialog = true },
                                    onAcceptCarryForward = { amount ->
                                        viewModel.setOpeningBalance(amount, OpeningBalanceSource.CARRY_FORWARD)
                                    },
                                    onQuickAddTransaction = { type ->
                                        txFormInitialType = type
                                        editingTx = null
                                        showTxForm = true
                                    },
                                    onOpenSmartInput = {
                                        smartInputInitialPrompt = ""
                                        showSmartInputModal = true
                                    },
                                    onNavigateToTransactions = { currentTab = AppTab.TRANSACTIONS },
                                    onNavigateToAnalytics = { currentTab = AppTab.ANALYTICS },
                                    onNavigateToProfile = { currentTab = AppTab.PROFILE },
                                    onSelectTransaction = { tx -> editingTx = tx },
                                    onCycleVisualStyle = { viewModel.cycleVisualStyle() },
                                )

                                AppTab.TRANSACTIONS -> TransactionsScreen(
                                    uiState = uiState,
                                    onPreviousPeriod = { viewModel.goToPreviousPeriod() },
                                    onNextPeriod = { viewModel.goToNextPeriod() },
                                    onSelectPeriod = { viewModel.selectPeriod(it) },
                                    onOpenAddManual = {
                                        txFormInitialType = TransactionType.EXPENSE
                                        editingTx = null
                                        showTxForm = true
                                    },
                                    onOpenSmartInput = {
                                        smartInputInitialPrompt = ""
                                        showSmartInputModal = true
                                    },
                                    onOpenCsvImport = {
                                        openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    onExportCsv = {
                                        pendingCsvExportAll = false
                                        createCsvLauncher.launch("CatatUangku_${uiState.selectedPeriodKey}.csv")
                                    },
                                    onEditTransaction = { tx -> editingTx = tx },
                                    onSoftDeleteTransaction = { id -> viewModel.softDeleteTransaction(id) },
                                )

                                AppTab.ANALYTICS -> AnalyticsScreen(
                                    uiState = uiState,
                                    aiAuditState = aiAuditState,
                                    auditFollowUpText = auditFollowUpText,
                                    auditFollowUpLoading = auditFollowUpLoading,
                                    onPreviousPeriod = { viewModel.goToPreviousPeriod() },
                                    onNextPeriod = { viewModel.goToNextPeriod() },
                                    onSelectPeriod = { viewModel.selectPeriod(it) },
                                    onSelectAuditRangePreset = { viewModel.selectAuditRangePreset(it) },
                                    onSetAuditCustomDateRange = { start, end -> viewModel.setAuditCustomDateRange(start, end) },
                                    onRunFinancialAudit = { viewModel.runFinancialAudit() },
                                    onRunFinancialAuditFast = { viewModel.runFinancialAudit(com.example.data.local.LightAiModelOption.FLASH_LITE_35) },
                                    onRefreshAiSessionAndRetryAudit = { viewModel.refreshAiSessionAndRetryAudit() },
                                    onCancelFinancialAudit = { viewModel.cancelFinancialAudit() },
                                    onSelectSavedAuditReport = { viewModel.selectSavedAuditReport(it) },
                                    onDeleteSavedAuditReport = { viewModel.deleteSavedAuditReport(it) },
                                    onAskAuditFollowUp = { viewModel.askAuditFollowUp(it) },
                                    onSaveBudget = { catId, catName, limit -> viewModel.saveBudget(catId, catName, limit) },
                                    onDeleteBudget = { viewModel.deleteBudget(it) },
                                    onSaveSavingsGoal = { viewModel.saveSavingsGoal(it) },
                                    onContributeSavingsGoal = { g, a -> viewModel.contributeSavingsGoal(g, a) },
                                    onDeleteSavingsGoal = { viewModel.deleteSavingsGoal(it) },
                                    onAddDebt = { t, p, amt, due, notes -> viewModel.addDebtReceivable(t, p, amt, due, notes) },
                                    onRecordDebtInstallment = { d, paid, amt, notes -> viewModel.recordDebtInstallment(d, paid, amt, notes) },
                                    onDeleteDebt = { viewModel.deleteDebt(it) },
                                    onSaveRecurring = { viewModel.saveRecurring(it) },
                                    onConfirmRecurring = { viewModel.confirmRecurring(it) },
                                    onSkipRecurring = { viewModel.skipRecurring(it) },
                                    onDeleteRecurring = { viewModel.deleteRecurring(it) },
                                )

                                AppTab.ASSISTANT -> AssistantScreen(
                                    assistantState = assistantState,
                                    onSendMessage = { viewModel.sendAssistantMessage(it) },
                                    onNavigateRoute = { route ->
                                        currentTab = AppTab.entries.firstOrNull { it.route == route } ?: AppTab.DASHBOARD
                                    },
                                    onPrepareSmartDraft = { draftText ->
                                        smartInputInitialPrompt = draftText
                                        showSmartInputModal = true
                                        viewModel.parseSmartText(draftText)
                                    },
                                    onRefreshAiSessionAndRetry = { viewModel.refreshAiSessionAndRetryAssistant() },
                                )

                                AppTab.PROFILE -> ProfileSettingsScreen(
                                    uiState = uiState,
                                    onUpdateProfile = { name, avatar, clearGallery ->
                                        viewModel.updateProfile(name, avatar, clearGallery)
                                    },
                                    onUpdateVisualStyle = { viewModel.updateVisualStyle(it) },
                                    onPickGalleryAvatar = { viewModel.saveCustomAvatarFromUri(it) },
                                    onClearGalleryAvatar = { viewModel.clearCustomAvatar() },
                                    onUpdateTheme = { viewModel.updateTheme(it) },
                                    onUpdateCompactRupiah = { viewModel.updateCompactRupiah(it) },
                                    onUpdatePin = { viewModel.updatePin(it) },
                                    onUpdateAiSettings = { en, model, limit -> viewModel.updateAiSettings(en, model, limit) },
                                    onUpdateNotificationPrefs = { rem, mask -> viewModel.updateNotificationPrefs(rem, mask) },
                                    onAddCategory = { name, type -> viewModel.addCategory(name, type) },
                                    onUpdateCategory = { viewModel.updateCategory(it) },
                                    onSetCategoryActive = { cat, active -> viewModel.setCategoryActive(cat, active) },
                                    onOpenOpeningBalance = { showOpeningBalanceDialog = true },
                                    onExportPdf = {
                                        pendingExportDialogFormat = com.example.ui.viewmodel.ExportFormat.PDF
                                    },
                                    onExportCsvPeriod = {
                                        pendingExportDialogFormat = com.example.ui.viewmodel.ExportFormat.CSV
                                    },
                                    onExportCsvAll = {
                                        pendingExportRange = null
                                        pendingCsvExportAll = true
                                        createCsvLauncher.launch("CatatUangku_SemuaPeriode.csv")
                                    },
                                    onImportCsv = {
                                        openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    onBackupJson = {
                                        pendingExportDialogFormat = com.example.ui.viewmodel.ExportFormat.JSON
                                    },
                                    onRestoreJson = {
                                        openJsonRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onRestoreTransaction = { viewModel.restoreTransaction(it) },
                                    onPermanentDeleteTransaction = { viewModel.permanentDeleteTransaction(it) },
                                    onEmptyTrash = { viewModel.emptyTrash() },
                                    onLoadPrdTestScenario = { viewModel.loadPrd55TestScenario() },
                                    onClearPrdTestData = { viewModel.clearPrdTestData() },
                                    aiDiagnosticLoading = aiDiagnosticLoading,
                                    aiDiagnosticStatus = aiDiagnosticStatus,
                                    onRunAiDiagnostic = { viewModel.runAiSecurityDiagnostic() },
                                    appCheckDebugInfo = appCheckDebugInfo,
                                    onSetPersonalDebugToken = { viewModel.setPersonalDebugTokenEnabled(it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
