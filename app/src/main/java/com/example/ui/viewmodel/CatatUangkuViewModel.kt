package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiFinancialService
import com.example.ai.AssistantChatMessage
import com.example.ai.SmartInputDraft
import com.example.data.export.BankStylePdfGenerator
import com.example.data.export.CsvCodec
import com.example.data.export.CsvRawTable
import com.example.data.export.JsonBackupManager
import com.example.data.export.JsonBackupPreview
import com.example.data.export.UserProfileBackup
import com.example.data.local.AiAuditReportEntity
import com.example.data.local.AuditHistoryEntity
import com.example.data.local.CatatUangkuDatabase
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtInstallmentEntity
import com.example.data.local.DebtReceivableEntity
import com.example.data.local.DebtType
import com.example.data.local.InputMethod
import com.example.data.local.LightAiModelOption
import com.example.data.local.MonthlyBalanceEntity
import com.example.data.local.OpeningBalanceSource
import com.example.data.local.RecurringTransactionEntity
import com.example.data.local.SavingsGoalEntity
import com.example.data.local.SettingsStore
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.UserPreferences
import com.example.data.repository.LedgerRepository
import com.example.domain.AuditDateRange
import com.example.domain.AuditDateRangePreset
import com.example.domain.AuditRangeCalculator
import com.example.domain.AuditRangeSnapshot
import com.example.domain.BudgetStatus
import com.example.domain.DeepAuditReportCodec
import com.example.domain.Formatters
import com.example.domain.LedgerCalculator
import com.example.domain.MonthlyHistoryItem
import com.example.domain.PeriodComparison
import com.example.domain.PeriodSummary
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.VisualStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

private const val TAG = "CatatUangkuViewModel"

sealed interface AiAuditUiState {
    data object Idle : AiAuditUiState
    data class Loading(
        val stageTitle: String = "Menyiapkan Audit Mendalam...",
        val detailMessage: String = "Menghitung 100% transaksi, anggaran, tabungan & utang/piutang...",
        val modelLabel: String = "Rantai 3 model resmi (maks 90 dtk/model)",
        val progressFraction: Float? = null,
    ) : AiAuditUiState

    data class Ready(
        val report: AiAuditReportEntity,
    ) : AiAuditUiState

    data class Error(
        val message: String,
        val isAppCheckError: Boolean = false,
    ) : AiAuditUiState
}

sealed interface SmartInputUiState {
    data object Idle : SmartInputUiState
    data class Parsing(val label: String) : SmartInputUiState
    data class Preview(
        val draft: SmartInputDraft,
        val potentialDuplicates: List<TransactionEntity>,
    ) : SmartInputUiState

    data class Error(
        val message: String,
        val isAppCheckError: Boolean = false,
    ) : SmartInputUiState
}

data class AssistantUiState(
    val messages: List<AssistantChatMessage> = listOf(
        AssistantChatMessage(
            isUser = false,
            text = "Halo! Saya App Assistant Catat Uangku. Saya siap membantu menjelaskan cara memakai fitur aplikasi, memahami grafik dan saldo, atau menyiapkan draf pencatatan transaksi Anda.\n\nCatatan: Untuk analisis keuangan mendalam, buka tab Analisis > AI Financial Auditor.",
        ),
    ),
    val isLoading: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val isAppCheckError: Boolean = false,
)

data class AppCheckDebugInfo(
    /** True for debug APKs running on a physical phone. */
    val supported: Boolean = false,
    val personalModeActive: Boolean = false,
    val token: String? = null,
)

enum class ExportFormat(val label: String, val mimeType: String, val extension: String) {
    PDF("Laporan PDF", "application/pdf", "pdf"),
    CSV("Data CSV", "text/csv", "csv"),
    JSON("Backup JSON", "application/json", "json"),
}

data class ExportDateRange(
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val label: String,
    val fileTag: String,
    val isCurrentMonth: Boolean = false,
)

data class CoreLedgerData(
    val categories: List<CategoryEntity> = emptyList(),
    val activeTransactions: List<TransactionEntity> = emptyList(),
    val trashedTransactions: List<TransactionEntity> = emptyList(),
    val monthlyBalances: List<MonthlyBalanceEntity> = emptyList(),
    val budgets: List<com.example.data.local.BudgetEntity> = emptyList(),
)

data class SecondaryToolsData(
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val debts: List<DebtReceivableEntity> = emptyList(),
    val debtInstallments: List<DebtInstallmentEntity> = emptyList(),
    val recurring: List<RecurringTransactionEntity> = emptyList(),
    val auditHistory: List<AuditHistoryEntity> = emptyList(),
    val aiReports: List<AiAuditReportEntity> = emptyList(),
)

private data class NavigationSelectionState(
    val periodKey: String,
    val auditRange: AuditDateRange,
    val selectedAuditKey: String?,
)

data class CatatUangkuUiState(
    val isLoaded: Boolean = false,
    val selectedPeriodKey: String = Formatters.currentPeriodKey(),
    val userPreferences: UserPreferences = UserPreferences(),
    val categories: List<CategoryEntity> = emptyList(),
    val activeTransactions: List<TransactionEntity> = emptyList(),
    val trashedTransactions: List<TransactionEntity> = emptyList(),
    val periodSummary: PeriodSummary = LedgerCalculator.calculatePeriodSummary(
        Formatters.currentPeriodKey(),
        null,
        emptyList(),
    ),
    val periodComparison: PeriodComparison = PeriodComparison(
        previousPeriodKey = Formatters.previousPeriodKey(Formatters.currentPeriodKey()),
        hasPreviousData = false,
        incomeDelta = 0L,
        incomeDeltaPercent = null,
        expenseDelta = 0L,
        expenseDeltaPercent = null,
        closingDelta = 0L,
    ),
    val carryForwardSuggestion: Long? = null,
    val monthlyHistory: List<MonthlyHistoryItem> = emptyList(),
    val budgetStatuses: List<BudgetStatus> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val debts: List<DebtReceivableEntity> = emptyList(),
    val debtInstallments: List<DebtInstallmentEntity> = emptyList(),
    val recurringTransactions: List<RecurringTransactionEntity> = emptyList(),
    val auditHistory: List<AuditHistoryEntity> = emptyList(),
    val auditDateRange: AuditDateRange = AuditRangeCalculator.currentMonthRange(),
    val auditRangeSnapshot: AuditRangeSnapshot = AuditRangeCalculator.buildSnapshot(
        range = AuditRangeCalculator.currentMonthRange(),
        allActiveTransactions = emptyList(),
        allBudgets = emptyList(),
        savingsGoals = emptyList(),
        debts = emptyList(),
        debtInstallments = emptyList(),
    ),
    val savedAuditReports: List<AiAuditReportEntity> = emptyList(),
    val selectedAuditReport: AiAuditReportEntity? = null,
    val savedAuditReportForPeriod: AiAuditReportEntity? = null,
    val hasTestData: Boolean = false,
)

class CatatUangkuViewModel(application: Application) : AndroidViewModel(application) {

    private val database = CatatUangkuDatabase.create(application)
    val repository = LedgerRepository(database)
    val settingsStore = SettingsStore(application)
    val aiService = AiFinancialService(application)

    private val _selectedPeriodKey = MutableStateFlow(Formatters.currentPeriodKey())
    private val _auditDateRange = MutableStateFlow(AuditRangeCalculator.currentMonthRange())
    private val _selectedAuditReportKey = MutableStateFlow<String?>(null)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _aiAuditState = MutableStateFlow<AiAuditUiState>(AiAuditUiState.Idle)
    val aiAuditState: StateFlow<AiAuditUiState> = _aiAuditState.asStateFlow()

    private val _auditFollowUpText = MutableStateFlow<String?>(null)
    val auditFollowUpText: StateFlow<String?> = _auditFollowUpText.asStateFlow()

    private val _auditFollowUpLoading = MutableStateFlow(false)
    val auditFollowUpLoading: StateFlow<Boolean> = _auditFollowUpLoading.asStateFlow()

    private val _smartInputState = MutableStateFlow<SmartInputUiState>(SmartInputUiState.Idle)
    val smartInputState: StateFlow<SmartInputUiState> = _smartInputState.asStateFlow()

    private val _assistantState = MutableStateFlow(AssistantUiState())
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val _pinUnlocked = MutableStateFlow(false)
    val pinUnlocked: StateFlow<Boolean> = _pinUnlocked.asStateFlow()

    private val _aiDiagnosticLoading = MutableStateFlow(false)
    val aiDiagnosticLoading: StateFlow<Boolean> = _aiDiagnosticLoading.asStateFlow()

    private val _aiDiagnosticStatus = MutableStateFlow<String?>(null)
    val aiDiagnosticStatus: StateFlow<String?> = _aiDiagnosticStatus.asStateFlow()

    private val _appCheckDebugInfo = MutableStateFlow(AppCheckDebugInfo())
    val appCheckDebugInfo: StateFlow<AppCheckDebugInfo> = _appCheckDebugInfo.asStateFlow()

    private var auditJob: Job? = null
    private var followUpJob: Job? = null
    private var smartInputJob: Job? = null
    private var assistantJob: Job? = null

    private val coreLedgerFlow = combine(
        repository.allCategories,
        repository.allActiveTransactions,
        repository.trashedTransactions,
        repository.allMonthlyBalances,
        repository.allBudgets,
    ) { cats, activeTx, trashTx, balances, budgets ->
        CoreLedgerData(cats, activeTx, trashTx, balances, budgets)
    }

    private val secondaryToolsFlow = combine(
        repository.allSavingsGoals,
        repository.allDebts,
        repository.allDebtInstallments,
        repository.allRecurring,
        repository.recentAuditHistory,
    ) { goals, debts, installments, recurring, history ->
        SecondaryToolsData(goals, debts, installments, recurring, history)
    }.combine(repository.allAiAuditReports) { secondary, reports ->
        secondary.copy(aiReports = reports)
    }

    private val selectionFlow = combine(
        _selectedPeriodKey,
        _auditDateRange,
        _selectedAuditReportKey,
    ) { periodKey, auditRange, selectedAuditKey ->
        NavigationSelectionState(periodKey, auditRange, selectedAuditKey)
    }

    val uiState: StateFlow<CatatUangkuUiState> = combine(
        selectionFlow,
        settingsStore.preferences,
        coreLedgerFlow,
        secondaryToolsFlow,
    ) { selection, prefs, core, secondary ->
        val periodKey = selection.periodKey
        val auditRange = selection.auditRange
        val balanceMap = core.monthlyBalances.associateBy { it.period }
        val currentBalance = balanceMap[periodKey]
        val prevKey = Formatters.previousPeriodKey(periodKey)
        val prevBalance = balanceMap[prevKey]

        val summary = LedgerCalculator.calculatePeriodSummary(
            periodKey = periodKey,
            monthlyBalance = currentBalance,
            allActiveTransactions = core.activeTransactions,
        )
        val prevSummary = LedgerCalculator.calculatePeriodSummary(
            periodKey = prevKey,
            monthlyBalance = prevBalance,
            allActiveTransactions = core.activeTransactions,
        )
        val comparison = LedgerCalculator.calculatePeriodComparison(summary, prevSummary)

        val carryForward = if (currentBalance == null &&
            (prevSummary.totalTransactions > 0 || prevSummary.openingBalanceConfigured)
        ) {
            prevSummary.closingBalance
        } else {
            null
        }

        val monthlyHistory = LedgerCalculator.calculateMonthlyHistory(
            allActiveTransactions = core.activeTransactions,
            allMonthlyBalances = core.monthlyBalances,
        )
        val budgetStatuses = LedgerCalculator.calculateBudgetStatuses(
            periodKey = periodKey,
            budgets = core.budgets,
            activeTransactions = core.activeTransactions,
        )

        val auditSnapshot = AuditRangeCalculator.buildSnapshot(
            range = auditRange,
            allActiveTransactions = core.activeTransactions,
            allBudgets = core.budgets,
            savingsGoals = secondary.savingsGoals,
            debts = secondary.debts,
            debtInstallments = secondary.debtInstallments,
        )

        val sortedReports = secondary.aiReports.sortedByDescending { it.generatedAt }
        val explicitReport = selection.selectedAuditKey?.let { key ->
            sortedReports.firstOrNull { it.periodKey == key }
        }
        val matchingRangeReport = sortedReports.firstOrNull { report ->
            val decoded = DeepAuditReportCodec.decodeOrNull(report.reportMarkdown)
            if (decoded != null) {
                decoded.rangeKey == auditRange.rangeKey
            } else {
                auditRange.preset == AuditDateRangePreset.CURRENT_MONTH && report.periodKey == periodKey
            }
        }
        val activeAuditReport = explicitReport ?: matchingRangeReport
        val savedReportForPeriod = sortedReports.firstOrNull { it.periodKey == periodKey }

        CatatUangkuUiState(
            isLoaded = true,
            selectedPeriodKey = periodKey,
            userPreferences = prefs,
            categories = core.categories,
            activeTransactions = core.activeTransactions,
            trashedTransactions = core.trashedTransactions,
            periodSummary = summary,
            periodComparison = comparison,
            carryForwardSuggestion = carryForward,
            monthlyHistory = monthlyHistory,
            budgetStatuses = budgetStatuses,
            savingsGoals = secondary.savingsGoals,
            debts = secondary.debts,
            debtInstallments = secondary.debtInstallments,
            recurringTransactions = secondary.recurring,
            auditHistory = secondary.auditHistory,
            auditDateRange = auditRange,
            auditRangeSnapshot = auditSnapshot,
            savedAuditReports = sortedReports,
            selectedAuditReport = activeAuditReport,
            savedAuditReportForPeriod = savedReportForPeriod,
            hasTestData = core.activeTransactions.any { it.isTestData },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CatatUangkuUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultCategoriesSeeded()
        }
        refreshAppCheckDebugInfo()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun selectPeriod(periodKey: String) {
        _selectedPeriodKey.value = periodKey
    }

    fun goToPreviousPeriod() = selectPeriod(Formatters.previousPeriodKey(_selectedPeriodKey.value))

    fun goToNextPeriod() = selectPeriod(Formatters.nextPeriodKey(_selectedPeriodKey.value))

    fun unlockWithPin(enteredPin: String): Boolean {
        val ok = SettingsStore.verifyPin(enteredPin, uiState.value.userPreferences.pinHash)
        if (ok) _pinUnlocked.value = true
        return ok
    }

    // --- Transactions ---

    fun addTransaction(
        type: TransactionType,
        amount: Long,
        category: CategoryEntity?,
        fallbackCategoryName: String,
        dateMillis: Long,
        description: String,
        notes: String,
        attachmentUri: String?,
        inputMethod: InputMethod = InputMethod.MANUAL,
    ) {
        viewModelScope.launch {
            try {
                repository.addTransaction(
                    type = type,
                    amount = amount,
                    categoryId = category?.id,
                    categoryNameSnapshot = category?.name ?: fallbackCategoryName.ifBlank { "Lainnya" },
                    dateMillis = dateMillis,
                    description = description,
                    notes = notes,
                    attachmentUri = attachmentUri,
                    inputMethod = inputMethod,
                )
                showMessage("${type.labelId} ${Formatters.formatRupiah(amount)} berhasil disimpan.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal menyimpan transaksi.")
            }
        }
    }

    fun updateTransaction(updated: TransactionEntity) {
        viewModelScope.launch {
            try {
                repository.updateTransaction(updated)
                showMessage("Transaksi diperbarui & saldo dihitung ulang.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal memperbarui transaksi.")
            }
        }
    }

    fun softDeleteTransaction(id: String) {
        viewModelScope.launch {
            repository.softDeleteTransaction(id)
            showMessage("Transaksi dipindahkan ke Tempat Sampah.")
        }
    }

    fun restoreTransaction(id: String) {
        viewModelScope.launch {
            repository.restoreTransaction(id)
            showMessage("Transaksi berhasil dipulihkan.")
        }
    }

    fun permanentDeleteTransaction(id: String) {
        viewModelScope.launch {
            repository.permanentDeleteTransaction(id)
            showMessage("Transaksi dihapus permanen.")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
            showMessage("Tempat Sampah dikosongkan.")
        }
    }

    fun findPotentialDuplicates(
        type: TransactionType,
        amount: Long,
        dateMillis: Long,
        description: String,
        excludeId: String? = null,
    ): List<TransactionEntity> = LedgerCalculator.findPotentialDuplicates(
        type = type,
        amount = amount,
        dateMillis = dateMillis,
        description = description,
        existingActive = uiState.value.activeTransactions,
        excludeId = excludeId,
    )

    // --- Opening Balance ---

    fun setOpeningBalance(amount: Long, source: OpeningBalanceSource, periodKey: String = _selectedPeriodKey.value) {
        viewModelScope.launch {
            repository.setOpeningBalance(periodKey, amount, source)
            showMessage("Saldo awal ${Formatters.formatPeriodLabel(periodKey)} disimpan: ${Formatters.formatRupiah(amount)}.")
        }
    }

    // --- Categories ---

    fun addCategory(name: String, type: TransactionType, iconKey: String = "category", colorKey: String = "blue") {
        viewModelScope.launch {
            try {
                repository.addCategory(name, type, iconKey, colorKey)
                showMessage("Kategori '$name' ditambahkan.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal menambahkan kategori.")
            }
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.updateCategory(category)
            showMessage("Kategori '${category.name}' diperbarui (histori transaksi lama tetap utuh).")
        }
    }

    fun setCategoryActive(category: CategoryEntity, active: Boolean) {
        viewModelScope.launch {
            repository.setCategoryActive(category, active)
            val status = if (active) "diaktifkan kembali" else "diarsipkan (tetap tampil di histori lama)"
            showMessage("Kategori '${category.name}' $status.")
        }
    }

    // --- Budgets ---

    fun saveBudget(categoryId: String?, categoryName: String, limitAmount: Long, existingId: String? = null) {
        viewModelScope.launch {
            try {
                repository.saveBudget(
                    periodKey = _selectedPeriodKey.value,
                    categoryId = categoryId,
                    categoryNameSnapshot = categoryName,
                    limitAmount = limitAmount,
                    existingId = existingId,
                )
                showMessage("Anggaran $categoryName disimpan.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal menyimpan anggaran.")
            }
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch {
            repository.deleteBudget(id)
            showMessage("Anggaran dihapus.")
        }
    }

    // --- Savings Goals ---

    fun saveSavingsGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch {
            repository.saveSavingsGoal(goal)
            showMessage("Target tabungan '${goal.name}' disimpan.")
        }
    }

    fun contributeSavingsGoal(goal: SavingsGoalEntity, amount: Long) {
        viewModelScope.launch {
            try {
                repository.addSavingsContribution(goal, amount)
                showMessage("Alokasi ${Formatters.formatRupiah(amount)} ditambahkan ke '${goal.name}'.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal mencatat kontribusi tabungan.")
            }
        }
    }

    fun deleteSavingsGoal(id: String) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(id)
            showMessage("Target tabungan dihapus.")
        }
    }

    // --- Debts & Receivables ---

    fun addDebtReceivable(
        type: DebtType,
        counterparty: String,
        principal: Long,
        dueDateMillis: Long?,
        notes: String,
    ) {
        viewModelScope.launch {
            try {
                repository.addDebtReceivable(
                    type = type,
                    counterpartyName = counterparty,
                    principalAmount = principal,
                    recordDateMillis = System.currentTimeMillis(),
                    dueDateMillis = dueDateMillis,
                    notes = notes,
                )
                showMessage("${type.labelId} kepada/dari $counterparty berhasil dicatat.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal mencatat utang/piutang.")
            }
        }
    }

    fun recordDebtInstallment(debt: DebtReceivableEntity, existingPaid: Long, amount: Long, notes: String) {
        viewModelScope.launch {
            try {
                repository.recordDebtInstallment(
                    debt = debt,
                    existingPaidTotal = existingPaid,
                    amount = amount,
                    paidDateMillis = System.currentTimeMillis(),
                    notes = notes,
                )
                showMessage("Cicilan ${Formatters.formatRupiah(amount)} dicatat.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal mencatat cicilan.")
            }
        }
    }

    fun deleteDebt(id: String) {
        viewModelScope.launch {
            repository.deleteDebt(id)
            showMessage("Catatan utang/piutang dihapus.")
        }
    }

    // --- Recurring Transactions ---

    fun saveRecurring(item: RecurringTransactionEntity) {
        viewModelScope.launch {
            try {
                repository.saveRecurring(item)
                showMessage("Jadwal berulang '${item.description}' disimpan.")
            } catch (e: Exception) {
                showMessage(e.message ?: "Gagal menyimpan jadwal berulang.")
            }
        }
    }

    fun confirmRecurring(item: RecurringTransactionEntity) {
        viewModelScope.launch {
            repository.confirmRecurringOccurrence(item)
            showMessage("Transaksi terjadwal '${item.description}' dikonfirmasi & masuk ke saldo.")
        }
    }

    fun skipRecurring(item: RecurringTransactionEntity) {
        viewModelScope.launch {
            repository.skipRecurringOccurrence(item)
            showMessage("Jadwal '${item.description}' dilewati ke periode berikutnya.")
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            repository.deleteRecurring(id)
            showMessage("Jadwal transaksi berulang dihapus.")
        }
    }

    // --- AI Financial Auditor (Deep 100% Analysis + 4-Model Cascade) ---

    private fun checkAiAvailability(): String? {
        val prefs = uiState.value.userPreferences
        if (!prefs.aiEnabled) {
            return "Fitur AI sedang dinonaktifkan di Pengaturan. Aktifkan kembali pada menu Profil > Kontrol AI."
        }
        if (prefs.aiCallsToday >= prefs.aiDailyLimit) {
            return "Batas pemakaian AI harian (${prefs.aiDailyLimit}x/hari) telah tercapai. Anda dapat menyesuaikan batas ini di menu Profil."
        }
        if (!aiService.isOnline()) {
            return "Perangkat sedang offline. Pencatatan lokal tetap berjalan penuh, namun analisis AI membutuhkan koneksi internet."
        }
        return null
    }

    fun selectAuditRangePreset(preset: AuditDateRangePreset) {
        val nextRange = when (preset) {
            AuditDateRangePreset.CURRENT_MONTH -> AuditRangeCalculator.currentMonthRange()
            AuditDateRangePreset.LAST_2_MONTHS -> AuditRangeCalculator.lastTwoMonthsRange()
            AuditDateRangePreset.CUSTOM -> {
                val existing = _auditDateRange.value
                AuditRangeCalculator.customRange(existing.startMillis, existing.endMillis)
            }
        }
        _auditDateRange.value = nextRange
        _selectedAuditReportKey.value = null
        _auditFollowUpText.value = null
        if (_aiAuditState.value !is AiAuditUiState.Loading) {
            _aiAuditState.value = AiAuditUiState.Idle
        }
    }

    fun setAuditCustomDateRange(startMillis: Long, endMillis: Long) {
        _auditDateRange.value = AuditRangeCalculator.customRange(startMillis, endMillis)
        _selectedAuditReportKey.value = null
        _auditFollowUpText.value = null
        if (_aiAuditState.value !is AiAuditUiState.Loading) {
            _aiAuditState.value = AiAuditUiState.Idle
        }
    }

    fun selectSavedAuditReport(reportKey: String) {
        _selectedAuditReportKey.value = reportKey
        _auditFollowUpText.value = null
        if (_aiAuditState.value !is AiAuditUiState.Loading) {
            _aiAuditState.value = AiAuditUiState.Idle
        }
    }

    fun deleteSavedAuditReport(reportKey: String) {
        viewModelScope.launch {
            repository.deleteAiAuditReport(reportKey)
            if (_selectedAuditReportKey.value == reportKey) {
                _selectedAuditReportKey.value = null
            }
            val currentAudit = _aiAuditState.value
            if (currentAudit is AiAuditUiState.Ready && currentAudit.report.periodKey == reportKey) {
                _aiAuditState.value = AiAuditUiState.Idle
            }
            _auditFollowUpText.value = null
            showMessage("Riwayat audit berhasil dihapus.")
        }
    }

    fun cancelFinancialAudit() {
        auditJob?.cancel()
        auditJob = null
        _aiAuditState.value = AiAuditUiState.Idle
        showMessage("Proses audit dibatalkan.")
    }

    fun runFinancialAudit(modelOverride: LightAiModelOption? = null) {
        val state = uiState.value
        val snapshot = state.auditRangeSnapshot
        if (snapshot.totalTransactions == 0) {
            _aiAuditState.value = AiAuditUiState.Error(
                "Belum ada transaksi tercatat pada rentang ${snapshot.range.label}. Pilih rentang tanggal lain atau catat transaksi terlebih dahulu.",
            )
            return
        }
        checkAiAvailability()?.let { reason ->
            _aiAuditState.value = AiAuditUiState.Error(reason)
            return
        }

        val fastOnly = modelOverride == LightAiModelOption.FLASH_LITE_35
        val preferredModel = state.userPreferences.preferredAuditorModel
        val orderedNames = AiFinancialService.orderedAuditCascade(preferredModel)
            .joinToString(" → ") { it.displayName.removePrefix("Gemini ") }
        auditJob?.cancel()
        auditJob = viewModelScope.launch {
            _aiAuditState.value = AiAuditUiState.Loading(
                stageTitle = "Menyiapkan 100% Data Audit",
                detailMessage = "Memetakan ${snapshot.totalTransactions} transaksi, ${snapshot.budgets.size} anggaran, ${snapshot.savingsGoals.size} tabungan & ${snapshot.debts.size} utang/piutang...",
                modelLabel = if (fastOnly) {
                    "Model 1/1: Gemini 3.5 Flash-Lite (maks 90 dtk)"
                } else {
                    "Rantai 3 Model: $orderedNames"
                },
                progressFraction = 0.08f,
            )
            _auditFollowUpText.value = null
            try {
                val (structuredReport, usedModelId) = aiService.runDeepFinancialAudit(
                    snapshot = snapshot,
                    preferredModel = preferredModel,
                    startFromFastOnly = fastOnly,
                    onProgress = { progress ->
                        _aiAuditState.value = AiAuditUiState.Loading(
                            stageTitle = progress.stageTitle,
                            detailMessage = progress.detailMessage,
                            modelLabel = progress.modelLabel,
                            progressFraction = progress.progressFraction,
                        )
                    },
                )

                val encodedJson = DeepAuditReportCodec.encode(structuredReport)
                val now = System.currentTimeMillis()
                val reportKey = "AUDIT_${snapshot.range.rangeKey}_$now"
                val entity = AiAuditReportEntity(
                    periodKey = reportKey,
                    reportMarkdown = encodedJson,
                    modelUsed = usedModelId,
                    dataFingerprint = snapshot.dataFingerprint,
                    generatedAt = now,
                )

                settingsStore.incrementAiCallCount()
                repository.saveAiAuditReport(entity)
                _selectedAuditReportKey.value = reportKey
                _aiAuditState.value = AiAuditUiState.Ready(report = entity)
                showMessage("Audit selesai • 100% (${snapshot.totalTransactions}/${snapshot.totalTransactions}) transaksi teranalisis.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Deep audit timed out across model cascade", e)
                _aiAuditState.value = AiAuditUiState.Error(
                    "Seluruh model melewati batas waktu 90 detik/model. Periksa koneksi internet lalu tekan Coba Lagi atau Coba Flash-Lite.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep audit failed", e)
                _aiAuditState.value = AiAuditUiState.Error(
                    message = AiFinancialService.formatUserFriendlyAiError("Gagal menjalankan AI Financial Auditor", e),
                    isAppCheckError = AiFinancialService.isAppCheckError(e),
                )
            }
        }
    }

    fun refreshAiSessionAndRetryAudit(fastOnly: Boolean = false) {
        viewModelScope.launch {
            _aiAuditState.value = AiAuditUiState.Loading(
                stageTitle = "Menyegarkan Sesi Keamanan AI",
                detailMessage = "Memperbarui token Firebase App Check sebelum menjalankan audit...",
                modelLabel = "Verifikasi Firebase App Check",
                progressFraction = 0.04f,
            )
            aiService.refreshAiSecuritySession()
            runFinancialAudit(
                modelOverride = if (fastOnly) LightAiModelOption.FLASH_LITE_35 else null,
            )
        }
    }

    fun runAiSecurityDiagnostic() {
        if (_aiDiagnosticLoading.value) return
        viewModelScope.launch {
            _aiDiagnosticLoading.value = true
            _aiDiagnosticStatus.value = "Memeriksa token Firebase App Check..."
            val res = aiService.checkAiSecurityStatus()
            _aiDiagnosticStatus.value = if (res.success) {
                "OK • Token Firebase App Check aktif (${com.example.ai.getAppCheckDiagnosticSummary()}). Layanan Gemini AI siap digunakan."
            } else {
                val buildHint = when {
                    com.example.ai.isPersonalDebugTokenMode() ->
                        "\n\nPenyebab paling umum: Debug Token di atas belum didaftarkan di Firebase Console " +
                            "(App Check > Apps > aplikasi Android > ⋮ > Manage debug tokens > Add debug token). " +
                            "Setelah didaftarkan, tunggu ±1 menit lalu cek lagi."
                    res.isSideloadedDebugOnDevice ->
                        "\n\nPenyebab umum: APK Debug di HP pribadi ditolak reCAPTCHA Enterprise. Gunakan mode Debug Token (tombol di atas)."
                    else -> ""
                }
                "GAGAL • Token App Check ditolak.\nDetail: ${res.diagnosticError ?: "Tidak diketahui"}\nInfo: ${com.example.ai.getAppCheckDiagnosticSummary()}$buildHint"
            }
            refreshAppCheckDebugInfo()
            _aiDiagnosticLoading.value = false
        }
    }

    /** Re-reads the active App Check mode/debug token for the settings UI. */
    fun refreshAppCheckDebugInfo() {
        val app = getApplication<Application>()
        _appCheckDebugInfo.value = AppCheckDebugInfo(
            supported = com.example.ai.isPersonalDebugTokenSupported(),
            personalModeActive = com.example.ai.isPersonalDebugTokenMode(),
            token = if (com.example.ai.isPersonalDebugTokenMode()) com.example.ai.getActiveDebugToken(app) else null,
        )
    }

    fun setPersonalDebugTokenEnabled(enabled: Boolean) {
        com.example.ai.setPersonalDebugTokenEnabled(getApplication<Application>(), enabled)
        _aiDiagnosticStatus.value = null
        refreshAppCheckDebugInfo()
    }

    fun askAuditFollowUp(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        checkAiAvailability()?.let { reason ->
            showMessage(reason)
            return
        }
        val state = uiState.value
        val activeEntity = (aiAuditState.value as? AiAuditUiState.Ready)?.report
            ?: state.selectedAuditReport
            ?: return

        val decoded = DeepAuditReportCodec.decodeOrNull(activeEntity.reportMarkdown)
        val reportContext = if (decoded != null) {
            DeepAuditReportCodec.buildFollowUpContext(decoded)
        } else {
            activeEntity.reportMarkdown
        }
        val rangeLabel = decoded?.rangeLabel ?: Formatters.formatPeriodLabel(activeEntity.periodKey)

        followUpJob?.cancel()
        followUpJob = viewModelScope.launch {
            _auditFollowUpLoading.value = true
            _auditFollowUpText.value = ""
            try {
                val reply = aiService.streamAuditFollowUp(
                    reportContext = reportContext,
                    rangeLabel = rangeLabel,
                    question = trimmed,
                ) { partial ->
                    _auditFollowUpText.value = partial
                }
                settingsStore.incrementAiCallCount()
                _auditFollowUpText.value = reply
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audit follow-up timed out", e)
                _auditFollowUpText.value = "Penjelasan lanjutan melebihi batas waktu 90 detik. Silakan coba kirim ulang pertanyaan."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audit follow-up failed", e)
                _auditFollowUpText.value = AiFinancialService.formatUserFriendlyAiError("Gagal memuat penjelasan lanjutan", e)
            } finally {
                _auditFollowUpLoading.value = false
            }
        }
    }

    // --- Smart Input (Text, Photo/OCR, Voice) ---

    fun resetSmartInput() {
        smartInputJob?.cancel()
        _smartInputState.value = SmartInputUiState.Idle
    }

    fun parseSmartText(rawText: String, method: InputMethod = InputMethod.TEXT) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return
        checkAiAvailability()?.let { reason ->
            _smartInputState.value = SmartInputUiState.Error(reason)
            return
        }
        smartInputJob?.cancel()
        smartInputJob = viewModelScope.launch {
            _smartInputState.value = SmartInputUiState.Parsing(
                if (method == InputMethod.VOICE) "Menafsirkan hasil suara..." else "Menganalisis teks transaksi...",
            )
            try {
                val draft = aiService.parseSmartTextInput(
                    rawText = trimmed,
                    categories = uiState.value.categories,
                    inputMethod = method,
                )
                settingsStore.incrementAiCallCount()
                val dups = findPotentialDuplicates(draft.type, draft.amount, draft.dateMillis, draft.description)
                _smartInputState.value = SmartInputUiState.Preview(draft = draft, potentialDuplicates = dups)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Smart text timed out", e)
                _smartInputState.value = SmartInputUiState.Error("Pemrosesan Smart Input melebihi batas waktu. Coba lagi atau gunakan input manual.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart text failed", e)
                _smartInputState.value = SmartInputUiState.Error(
                    message = AiFinancialService.formatUserFriendlyAiError("Gagal memproses input", e),
                    isAppCheckError = AiFinancialService.isAppCheckError(e),
                )
            }
        }
    }

    fun refreshAiSessionForSmartInput() {
        smartInputJob?.cancel()
        smartInputJob = viewModelScope.launch {
            _smartInputState.value = SmartInputUiState.Parsing("Menyegarkan sesi keamanan AI...")
            val refreshed = aiService.refreshAiSecuritySession()
            if (refreshed) {
                _smartInputState.value = SmartInputUiState.Idle
                showMessage("Sesi keamanan AI berhasil disegarkan. Silakan kirim ulang input Anda.")
            } else {
                _smartInputState.value = SmartInputUiState.Error(
                    message = "Belum dapat menyegarkan token App Check. Pastikan Tanggal & Waktu Otomatis aktif, internet stabil, dan Google Play Services aktif.\n\nDetail diagnostik: ${com.example.ai.getAppCheckDiagnosticSummary()}",
                    isAppCheckError = true,
                )
            }
        }
    }

    fun parseReceiptFromUri(uri: Uri) {
        checkAiAvailability()?.let { reason ->
            _smartInputState.value = SmartInputUiState.Error(reason)
            return
        }
        smartInputJob?.cancel()
        smartInputJob = viewModelScope.launch {
            _smartInputState.value = SmartInputUiState.Parsing("Memuat foto struk...")
            val decoded = withContext(Dispatchers.IO) {
                decodeDownsampledBitmap(uri, maxDimension = 1600)
            }
            if (decoded == null) {
                _smartInputState.value = SmartInputUiState.Error(
                    "Gagal membaca berkas gambar. Coba pilih atau ambil foto struk lainnya.",
                )
                return@launch
            }
            _smartInputState.value = SmartInputUiState.Parsing("Membaca struk dengan Gemini OCR...")
            try {
                val draft = aiService.parseReceiptPhoto(
                    bitmap = decoded,
                    attachmentUri = uri.toString(),
                    categories = uiState.value.categories,
                )
                settingsStore.incrementAiCallCount()
                val dups = if (draft.amount > 0L) {
                    findPotentialDuplicates(draft.type, draft.amount, draft.dateMillis, draft.description)
                } else {
                    emptyList()
                }
                _smartInputState.value = SmartInputUiState.Preview(draft = draft, potentialDuplicates = dups)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Receipt OCR timed out", e)
                _smartInputState.value = SmartInputUiState.Error("Pembacaan struk melebihi batas waktu. Pastikan gambar jelas dan koneksi stabil.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Receipt OCR failed", e)
                _smartInputState.value = SmartInputUiState.Error(
                    message = AiFinancialService.formatUserFriendlyAiError("Gagal membaca struk", e),
                    isAppCheckError = AiFinancialService.isAppCheckError(e),
                )
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        }
    }

    private fun decodeDownsampledBitmap(uri: Uri, maxDimension: Int): Bitmap? = runCatching {
        val resolver = getApplication<Application>().contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDimension * 2 || (rawH / sampleSize) > maxDimension * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to decode receipt bitmap from uri", err)
    }.getOrNull()

    fun parseReceiptBitmap(bitmap: Bitmap, attachmentUri: String?) {
        checkAiAvailability()?.let { reason ->
            _smartInputState.value = SmartInputUiState.Error(reason)
            return
        }
        smartInputJob?.cancel()
        smartInputJob = viewModelScope.launch {
            _smartInputState.value = SmartInputUiState.Parsing("Membaca struk dengan Gemini OCR...")
            try {
                val draft = aiService.parseReceiptPhoto(
                    bitmap = bitmap,
                    attachmentUri = attachmentUri,
                    categories = uiState.value.categories,
                )
                settingsStore.incrementAiCallCount()
                val dups = if (draft.amount > 0L) {
                    findPotentialDuplicates(draft.type, draft.amount, draft.dateMillis, draft.description)
                } else {
                    emptyList()
                }
                _smartInputState.value = SmartInputUiState.Preview(draft = draft, potentialDuplicates = dups)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Receipt OCR timed out", e)
                _smartInputState.value = SmartInputUiState.Error("Pembacaan struk melebihi batas waktu. Pastikan gambar jelas dan koneksi stabil.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Receipt OCR failed", e)
                _smartInputState.value = SmartInputUiState.Error(
                    message = AiFinancialService.formatUserFriendlyAiError("Gagal membaca struk", e),
                    isAppCheckError = AiFinancialService.isAppCheckError(e),
                )
            }
        }
    }

    // --- App Assistant (Tab Asisten AI) ---

    fun sendAssistantMessage(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val userMsg = AssistantChatMessage(isUser = true, text = trimmed)

        checkAiAvailability()?.let { reason ->
            _assistantState.update {
                it.copy(
                    messages = it.messages + userMsg + AssistantChatMessage(isUser = false, text = reason),
                    errorMessage = null,
                )
            }
            return
        }

        val currentHistory = _assistantState.value.messages
        val state = uiState.value

        assistantJob?.cancel()
        assistantJob = viewModelScope.launch {
            _assistantState.update {
                it.copy(
                    messages = it.messages + userMsg,
                    isLoading = true,
                    streamingText = "",
                    errorMessage = null,
                    isAppCheckError = false,
                )
            }
            try {
                val reply = aiService.streamAppAssistantReply(
                    historyMessages = currentHistory,
                    userQuestion = trimmed,
                    activePeriodLabel = Formatters.formatPeriodLabel(state.selectedPeriodKey),
                    activeTxCount = state.periodSummary.totalTransactions,
                ) { partial ->
                    _assistantState.update { it.copy(streamingText = partial) }
                }
                settingsStore.incrementAiCallCount()

                val suggestedRoute = detectSuggestedRoute(trimmed + " " + reply)
                val looksLikeTxDraft = Regex("\\b(\\d+\\s*(rb|ribu|jt|juta|k|000))\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(trimmed)

                _assistantState.update {
                    it.copy(
                        messages = it.messages + AssistantChatMessage(
                            isUser = false,
                            text = reply.ifBlank { "Maaf, saya belum menerima respons. Silakan coba lagi." },
                            suggestedRoute = suggestedRoute,
                            draftPromptText = if (looksLikeTxDraft) trimmed else null,
                        ),
                        isLoading = false,
                        streamingText = "",
                        isAppCheckError = false,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Assistant timed out", e)
                _assistantState.update {
                    it.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = "Respons App Assistant melebihi batas waktu. Periksa koneksi internet lalu coba lagi.",
                        isAppCheckError = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Assistant failed", e)
                _assistantState.update {
                    it.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = AiFinancialService.formatUserFriendlyAiError("Gagal terhubung ke App Assistant", e),
                        isAppCheckError = AiFinancialService.isAppCheckError(e),
                    )
                }
            }
        }
    }

    fun refreshAiSessionAndRetryAssistant() {
        val lastUserQuestion = _assistantState.value.messages.lastOrNull { it.isUser }?.text
        assistantJob?.cancel()
        assistantJob = viewModelScope.launch {
            _assistantState.update {
                it.copy(
                    isLoading = true,
                    streamingText = "Menyegarkan sesi keamanan AI...",
                    errorMessage = null,
                    isAppCheckError = false,
                )
            }
            val refreshed = aiService.refreshAiSecuritySession()
            if (!refreshed) {
                _assistantState.update {
                    it.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = "Belum dapat menyegarkan token App Check. Pastikan Tanggal & Waktu Otomatis aktif, internet stabil, dan Google Play Services aktif.\n\nDetail diagnostik: ${com.example.ai.getAppCheckDiagnosticSummary()}",
                        isAppCheckError = true,
                    )
                }
                return@launch
            }
            if (lastUserQuestion.isNullOrBlank()) {
                _assistantState.update {
                    it.copy(
                        isLoading = false,
                        streamingText = "",
                        errorMessage = null,
                        isAppCheckError = false,
                    )
                }
                showMessage("Sesi keamanan AI berhasil disegarkan.")
            } else {
                // Retry the last unanswered user message cleanly without duplicating the bubble.
                val historyWithoutLast = _assistantState.value.messages.dropLast(1)
                val state = uiState.value
                try {
                    val reply = aiService.streamAppAssistantReply(
                        historyMessages = historyWithoutLast,
                        userQuestion = lastUserQuestion,
                        activePeriodLabel = Formatters.formatPeriodLabel(state.selectedPeriodKey),
                        activeTxCount = state.periodSummary.totalTransactions,
                    ) { partial ->
                        _assistantState.update { it.copy(streamingText = partial) }
                    }
                    settingsStore.incrementAiCallCount()
                    val suggestedRoute = detectSuggestedRoute(lastUserQuestion + " " + reply)
                    val looksLikeTxDraft = Regex("\\b(\\d+\\s*(rb|ribu|jt|juta|k|000))\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn(lastUserQuestion)
                    _assistantState.update {
                        it.copy(
                            messages = it.messages + AssistantChatMessage(
                                isUser = false,
                                text = reply.ifBlank { "Maaf, saya belum menerima respons. Silakan coba lagi." },
                                suggestedRoute = suggestedRoute,
                                draftPromptText = if (looksLikeTxDraft) lastUserQuestion else null,
                            ),
                            isLoading = false,
                            streamingText = "",
                            errorMessage = null,
                            isAppCheckError = false,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Assistant retry after refresh failed", e)
                    _assistantState.update {
                        it.copy(
                            isLoading = false,
                            streamingText = "",
                            errorMessage = AiFinancialService.formatUserFriendlyAiError("Gagal terhubung ke App Assistant", e),
                            isAppCheckError = AiFinancialService.isAppCheckError(e),
                        )
                    }
                }
            }
        }
    }

    private fun detectSuggestedRoute(text: String): String? {
        val l = text.lowercase()
        return when {
            "auditor" in l || "anggaran" in l || "budget" in l || "grafik" in l || "tabungan" in l || "utang" in l || "berulang" in l -> "analisis"
            "transaksi" in l || "struk" in l || "impor csv" in l || "filter" in l -> "transaksi"
            "pdf" in l || "backup" in l || "kategori" in l || "pin" in l || "sampah" in l -> "profil"
            "dashboard" in l || "saldo awal" in l -> "dashboard"
            else -> null
        }
    }

    // --- Export / Import / Backup / PDF ---

    fun generateCsvForCurrentPeriod(allPeriods: Boolean): String {
        val list = if (allPeriods) {
            uiState.value.activeTransactions
        } else {
            uiState.value.activeTransactions.filter { it.periodKey == uiState.value.selectedPeriodKey }
        }
        return CsvCodec.exportTransactionsToCsv(list)
    }

    private var csvImportJob: Job? = null

    fun commitCsvImport(transactions: List<TransactionEntity>, previewSkippedDuplicates: Int = 0) {
        if (csvImportJob?.isActive == true) return
        csvImportJob = viewModelScope.launch {
            val result = repository.importTransactionsBatch(transactions)
            val totalSkipped = previewSkippedDuplicates + result.skippedDuplicateCount
            val imported = result.uniqueTransactions.size
            when {
                imported > 0 && totalSkipped > 0 ->
                    showMessage("$imported transaksi berhasil diimpor dari CSV ($totalSkipped data duplikat dilewati).")
                imported > 0 ->
                    showMessage("$imported transaksi berhasil diimpor dari CSV.")
                totalSkipped > 0 ->
                    showMessage("Semua data CSV sudah ada ($totalSkipped duplikat dilewati). Tidak ada data ganda yang masuk.")
                else ->
                    showMessage("Tidak ada transaksi baru untuk diimpor.")
            }
        }
    }

    fun exportPdfToUri(uri: Uri, range: ExportDateRange? = null) {
        val state = uiState.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val summary = when {
                        range == null || range.isCurrentMonth -> state.periodSummary
                        else -> {
                            val openingBalance = if (range.startMillis == null && range.endMillis == null) {
                                0L
                            } else {
                                // Use opening balance of the starting month if available and starting on day 1, else 0
                                val startPeriod = range.startMillis?.let { Formatters.periodKeyFromMillis(it) }
                                state.monthlyHistory.find { it.periodKey == startPeriod }?.openingBalance ?: 0L
                            }
                            LedgerCalculator.calculateCustomRangeSummary(
                                rangeKey = range.fileTag,
                                startMillis = range.startMillis,
                                endMillis = range.endMillis,
                                openingBalance = openingBalance,
                                openingConfigured = openingBalance != 0L,
                                allActiveTransactions = state.activeTransactions,
                            )
                        }
                    }
                    val customLabel = if (range == null || range.isCurrentMonth) null else range.label
                    val resolver = getApplication<Application>().contentResolver
                    val out = resolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Tidak dapat membuka berkas tujuan PDF.")
                    out.use { stream ->
                        BankStylePdfGenerator.generate(
                            outputStream = stream,
                            userName = state.userPreferences.displayName,
                            summary = summary,
                            customPeriodLabel = customLabel,
                        )
                    }
                }
            }
            result.onSuccess { reportId ->
                val suffix = range?.let { " (${it.label})" }.orEmpty()
                showMessage("Laporan PDF $reportId$suffix berhasil diekspor.")
            }.onFailure { err ->
                showMessage("Gagal mengekspor PDF: ${err.localizedMessage ?: "Kesalahan I/O"}")
            }
        }
    }

    fun exportCsvToUri(uri: Uri, allPeriods: Boolean = false, range: ExportDateRange? = null) {
        val list = when {
            range != null -> uiState.value.activeTransactions.filter { tx ->
                tx.deletedAt == null &&
                    (range.startMillis == null || tx.dateMillis >= range.startMillis) &&
                    (range.endMillis == null || tx.dateMillis <= range.endMillis)
            }.sortedBy { it.dateMillis }
            allPeriods -> uiState.value.activeTransactions
            else -> uiState.value.activeTransactions.filter { it.periodKey == uiState.value.selectedPeriodKey }
        }
        val csv = CsvCodec.exportTransactionsToCsv(list)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val out = resolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Tidak dapat membuka berkas tujuan CSV.")
                    out.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            result.onSuccess {
                val rangeInfo = range?.let { " (${list.size} transaksi • ${it.label})" } ?: " (${list.size} transaksi)"
                showMessage("Ekspor CSV$rangeInfo berhasil disimpan.")
            }.onFailure { err ->
                showMessage("Gagal mengekspor CSV: ${err.localizedMessage ?: "Kesalahan I/O"}")
            }
        }
    }

    fun readCsvFromUri(uri: Uri, onParsed: (CsvRawTable) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val raw = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    CsvCodec.parseCsv(raw)
                }
            }
            result.onSuccess { parsed ->
                if (parsed.headers.isEmpty() || parsed.rows.isEmpty()) {
                    showMessage("Berkas CSV kosong atau tidak memiliki baris data.")
                } else {
                    onParsed(parsed)
                }
            }.onFailure { err ->
                showMessage("Gagal membaca berkas CSV: ${err.localizedMessage ?: "Kesalahan I/O"}")
            }
        }
    }

    private fun buildUserProfileBackup(prefs: UserPreferences): UserProfileBackup {
        val customBase64 = prefs.customAvatarPath
            .takeIf { it.isNotBlank() }
            ?.let { path -> File(path) }
            ?.takeIf { it.exists() && it.isFile && it.length() in 1L..(2L * 1024L * 1024L) }
            ?.let { file ->
                runCatching {
                    Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                }.getOrNull()
            }
        return UserProfileBackup(
            displayName = prefs.displayName,
            avatarKey = prefs.avatarKey,
            customAvatarBase64 = customBase64,
            themePreference = prefs.themePreference.name,
            visualStyle = prefs.visualStyle.name,
        )
    }

    private fun saveRestoredAvatarFromBase64(base64: String?): String? {
        if (base64.isNullOrBlank()) return ""
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty() || bytes.size > 3 * 1024 * 1024) return@runCatching null
            val avatarDir = File(getApplication<Application>().filesDir, "avatar").apply { mkdirs() }
            clearAvatarDirFiles()
            val outFile = File(avatarDir, "user_avatar_restored_${System.currentTimeMillis()}.jpg")
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }.onFailure { err ->
            Log.w(TAG, "Failed to restore custom avatar from backup", err)
        }.getOrNull()
    }

    fun exportJsonBackupToUri(uri: Uri, range: ExportDateRange? = null) {
        val prefsSnapshot = uiState.value.userPreferences
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fullSnapshot = repository.exportFullSnapshot()
                    val snapshot = if (range != null && (range.startMillis != null || range.endMillis != null)) {
                        val filteredTx = fullSnapshot.transactions.filter { tx ->
                            (range.startMillis == null || tx.dateMillis >= range.startMillis) &&
                                (range.endMillis == null || tx.dateMillis <= range.endMillis)
                        }
                        fullSnapshot.copy(transactions = filteredTx)
                    } else {
                        fullSnapshot
                    }
                    val profileBackup = buildUserProfileBackup(prefsSnapshot)
                    val json = JsonBackupManager.serialize(snapshot, profile = profileBackup)
                    val resolver = getApplication<Application>().contentResolver
                    val out = resolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Tidak dapat membuka berkas backup JSON.")
                    out.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    }
                    snapshot.transactions.size
                }
            }
            result.onSuccess { txCount ->
                settingsStore.recordBackupTimestamp()
                val label = if (range == null || (range.startMillis == null && range.endMillis == null)) {
                    "penuh ($txCount transaksi + profil & avatar)"
                } else {
                    "($txCount transaksi • ${range.label} + profil & avatar)"
                }
                showMessage("Backup JSON $label berhasil disimpan.")
            }.onFailure { err ->
                showMessage("Gagal menyimpan backup JSON: ${err.localizedMessage ?: "Kesalahan I/O"}")
            }
        }
    }

    fun readJsonBackupFromUri(uri: Uri, onParsed: (JsonBackupPreview) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val raw = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    JsonBackupManager.parse(raw)
                }
            }
            result.onSuccess { preview ->
                onParsed(preview)
            }.onFailure {
                showMessage("Format berkas JSON backup tidak valid atau gagal dibaca.")
            }
        }
    }

    fun exportPdfToStream(outputStream: OutputStream, onDone: (Result<String>) -> Unit) {
        val state = uiState.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    BankStylePdfGenerator.generate(
                        outputStream = outputStream,
                        userName = state.userPreferences.displayName,
                        summary = state.periodSummary,
                    )
                }
            }
            result.onSuccess { reportId ->
                showMessage("Laporan PDF ($reportId) berhasil diekspor.")
            }.onFailure { err ->
                showMessage("Gagal mengekspor PDF: ${err.localizedMessage ?: "Kesalahan I/O"}")
            }
            onDone(result)
        }
    }

    fun createJsonBackup(onReady: (String) -> Unit) {
        val prefsSnapshot = uiState.value.userPreferences
        viewModelScope.launch {
            val json = withContext(Dispatchers.IO) {
                val snapshot = repository.exportFullSnapshot()
                val profileBackup = buildUserProfileBackup(prefsSnapshot)
                JsonBackupManager.serialize(snapshot, profile = profileBackup)
            }
            settingsStore.recordBackupTimestamp()
            onReady(json)
        }
    }

    fun parseJsonBackupPreview(rawJson: String): Result<JsonBackupPreview> =
        runCatching { JsonBackupManager.parse(rawJson) }

    fun restoreJsonBackup(preview: JsonBackupPreview, replaceExisting: Boolean) {
        viewModelScope.launch {
            try {
                repository.restoreFullSnapshot(preview.snapshot, replaceExisting)
                var profileRestored = false
                preview.profile?.let { profile ->
                    val restoredAvatarPath = withContext(Dispatchers.IO) {
                        if (!profile.customAvatarBase64.isNullOrBlank()) {
                            saveRestoredAvatarFromBase64(profile.customAvatarBase64)
                        } else if (replaceExisting) {
                            clearAvatarDirFiles()
                            ""
                        } else {
                            null
                        }
                    }
                    val themePref = profile.themePreference?.let { raw ->
                        runCatching { ThemePreference.valueOf(raw) }.getOrNull()
                    }
                    val visualStyle = profile.visualStyle?.let { raw ->
                        runCatching { VisualStyle.valueOf(raw) }.getOrNull()
                    }
                    settingsStore.restoreProfileFromBackup(
                        displayName = profile.displayName,
                        avatarKey = profile.avatarKey,
                        customAvatarPath = restoredAvatarPath,
                        themePreference = themePref,
                        visualStyle = visualStyle,
                    )
                    profileRestored = true
                }
                val profileSuffix = if (profileRestored) " beserta profil & avatar" else ""
                showMessage(
                    if (replaceExisting) {
                        "Pemulihan penuh selesai (${preview.snapshot.transactions.size} transaksi$profileSuffix)."
                    } else {
                        "Data cadangan berhasil digabungkan (${preview.snapshot.transactions.size} transaksi$profileSuffix)."
                    },
                )
            } catch (e: Exception) {
                showMessage("Gagal memulihkan cadangan: ${e.localizedMessage ?: "Format tidak valid."}")
            }
        }
    }

    // --- Settings & Test Scenario ---

    fun updateProfile(name: String, avatarKey: String, clearGalleryPhoto: Boolean = false) {
        viewModelScope.launch {
            settingsStore.updateProfile(name, avatarKey)
            if (clearGalleryPhoto) {
                withContext(Dispatchers.IO) { clearAvatarDirFiles() }
                settingsStore.updateCustomAvatarPath("")
            }
            showMessage("Profil diperbarui.")
        }
    }

    fun updateVisualStyle(style: VisualStyle) {
        viewModelScope.launch {
            settingsStore.updateVisualStyle(style)
            showMessage("Gaya tampilan diubah ke ${style.displayName}.")
        }
    }

    fun cycleVisualStyle() {
        val current = uiState.value.userPreferences.visualStyle
        val entries = VisualStyle.entries
        val next = entries[(entries.indexOf(current) + 1) % entries.size]
        updateVisualStyle(next)
    }

    fun saveCustomAvatarFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    val rawWidth = boundsOpts.outWidth
                    val rawHeight = boundsOpts.outHeight
                    if (rawWidth <= 0 || rawHeight <= 0) return@runCatching null

                    var sampleSize = 1
                    val maxDim = 512
                    while ((rawWidth / sampleSize) > maxDim * 2 || (rawHeight / sampleSize) > maxDim * 2) {
                        sampleSize *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val decoded = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@runCatching null

                    val squareSize = minOf(decoded.width, decoded.height)
                    val offsetX = (decoded.width - squareSize) / 2
                    val offsetY = (decoded.height - squareSize) / 2
                    val cropped = Bitmap.createBitmap(decoded, offsetX, offsetY, squareSize, squareSize)
                    val finalBitmap = if (squareSize > maxDim) {
                        Bitmap.createScaledBitmap(cropped, maxDim, maxDim, true)
                    } else {
                        cropped
                    }

                    val avatarDir = File(getApplication<Application>().filesDir, "avatar").apply { mkdirs() }
                    clearAvatarDirFiles()
                    val outFile = File(avatarDir, "user_avatar_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                    }
                    if (finalBitmap !== cropped) finalBitmap.recycle()
                    if (cropped !== decoded) cropped.recycle()
                    decoded.recycle()
                    outFile.absolutePath
                }.onFailure { err ->
                    Log.w(TAG, "Failed to save custom avatar", err)
                }.getOrNull()
            }

            if (savedPath != null) {
                settingsStore.updateCustomAvatarPath(savedPath)
                showMessage("Foto avatar dari galeri berhasil dipasang.")
            } else {
                showMessage("Gagal memuat foto dari galeri. Coba pilih gambar lain.")
            }
        }
    }

    fun clearCustomAvatar() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { clearAvatarDirFiles() }
            settingsStore.updateCustomAvatarPath("")
            showMessage("Foto galeri dihapus. Menggunakan avatar preset.")
        }
    }

    private fun clearAvatarDirFiles() {
        val avatarDir = File(getApplication<Application>().filesDir, "avatar")
        if (avatarDir.exists() && avatarDir.isDirectory) {
            avatarDir.listFiles()?.forEach { file -> runCatching { file.delete() } }
        }
    }

    fun updateTheme(theme: ThemePreference) {
        viewModelScope.launch { settingsStore.updateTheme(theme) }
    }

    fun updateCompactRupiah(compact: Boolean) {
        viewModelScope.launch { settingsStore.updateCompactRupiah(compact) }
    }

    fun updatePin(newPin: String) {
        viewModelScope.launch {
            settingsStore.setPin(newPin)
            _pinUnlocked.value = true
            showMessage(if (newPin.isBlank()) "PIN aplikasi dinonaktifkan." else "PIN aplikasi berhasil disimpan.")
        }
    }

    fun updateAiSettings(enabled: Boolean, model: LightAiModelOption, dailyLimit: Int) {
        viewModelScope.launch {
            settingsStore.updateAiSettings(enabled, model, dailyLimit)
            showMessage(
                if (enabled) {
                    "Fitur Gemini AI diaktifkan."
                } else {
                    "Fitur Gemini AI dinonaktifkan."
                },
            )
        }
    }

    fun updateNotificationPrefs(remindersEnabled: Boolean, maskLockScreen: Boolean) {
        viewModelScope.launch {
            settingsStore.updateNotificationPrefs(remindersEnabled, maskLockScreen)
            showMessage("Preferensi pengingat disimpan.")
        }
    }

    fun loadPrd55TestScenario() {
        viewModelScope.launch {
            repository.loadPrdSection55TestScenario(_selectedPeriodKey.value)
            showMessage("Data uji PRD Bagian 5.5 dimuat ke ${Formatters.formatPeriodLabel(_selectedPeriodKey.value)}.")
        }
    }

    fun clearPrdTestData() {
        viewModelScope.launch {
            repository.clearTestData()
            showMessage("Seluruh data uji telah dibersihkan.")
        }
    }
}
