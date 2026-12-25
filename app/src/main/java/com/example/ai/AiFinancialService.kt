package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtType
import com.example.data.local.InputMethod
import com.example.data.local.LightAiModelOption
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.AuditAnomalyItem
import com.example.domain.AuditExpenseCategoryReview
import com.example.domain.AuditFinancialPosition
import com.example.domain.AuditLeakItem
import com.example.domain.AuditRangeCalculator
import com.example.domain.AuditRangeSnapshot
import com.example.domain.AuditRecommendationItem
import com.example.domain.Formatters
import com.example.domain.LeakRiskLevel
import com.example.domain.StructuredAuditReport
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InvalidStateException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SerializationException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "AiFinancialService"
private const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
private const val FAST_MODEL_ID = "gemini-3.5-flash-lite"
private const val PRIMARY_INTERACTIVE_TIMEOUT_MS = 25_000L
private const val FALLBACK_INTERACTIVE_TIMEOUT_MS = 35_000L
private const val APP_CHECK_RETRY_BACKOFF_MS = 3_200L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:404|429|500|502|503|504)\\b")
private val NON_CASCADE_HTTP_STATUS_REGEX = Regex("\\b(?:401|403)\\b")
private val CASCADE_ADVANCE_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "not found",
    "not_found",
    "does not exist",
    "unsupported model",
    "model is not supported",
)

data class AuditProgressUpdate(
    val stageTitle: String,
    val detailMessage: String,
    val modelLabel: String,
    val progressFraction: Float?,
)

data class SmartInputDraft(
    val type: TransactionType,
    val amount: Long,
    val categoryName: String,
    val dateMillis: Long,
    val description: String,
    val notes: String,
    val inputMethod: InputMethod,
    val isReadable: Boolean = true,
    val warningMessage: String? = null,
    val attachmentUri: String? = null,
)

data class AssistantChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val suggestedRoute: String? = null,
    val draftPromptText: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

private data class BatchAuditSummary(
    val batchIndex: Int,
    val totalBatches: Int,
    val startTxNumber: Int,
    val endTxNumber: Int,
    val dateWindow: String,
    val leaks: List<String>,
    val anomalies: List<String>,
    val categoryObservations: List<String>,
)

class AiFinancialService(private val context: Context) {

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun deepAuditThinkingLevelFor(option: LightAiModelOption): ThinkingLevel = when (option) {
        // gemini-4-hydrogen & gemini-3.8-flash reject MINIMAL (HTTP 400); LOW balances audit depth & latency safely.
        LightAiModelOption.HYDROGEN -> ThinkingLevel.LOW
        LightAiModelOption.FLASH_38 -> ThinkingLevel.LOW
        LightAiModelOption.FLASH_LITE_35 -> ThinkingLevel.MINIMAL
    }

    private fun followUpThinkingLevelFor(option: LightAiModelOption): ThinkingLevel = when (option) {
        LightAiModelOption.FLASH_LITE_35 -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW
    }

    private val deepAuditorSystemInstruction by lazy {
        content {
            text(
                """
                Kamu adalah AI Financial Auditor & Penasihat Keuangan Pribadi profesional untuk aplikasi Android "Catat Uangku".

                PERAN & GAYA BAHASA WAJIB:
                - Tegas, tajam, dan analitis berbasis data nyata: sebutkan angka Rupiah eksak, frekuensi transaksi, persentase, dan target penghematan konkret (Rp).
                - Ramah, suportif, dan memotivasi seperti penasihat keuangan pribadi yang mendampingi pengguna bertumbuh (jangan menghakimi atau merendahkan).
                - Seluruh teks wajib dalam Bahasa Indonesia yang rapi, natural, dan mudah dipahami.

                ATURAN KERAS (ANTI-HALUSINASI):
                1. Analisis 100% hanya berdasarkan data transaksi, angka terhitung, anggaran, tabungan, dan utang/piutang yang diberikan di prompt.
                2. DILARANG mengarang nominal, tanggal, kategori, atau transaksi yang tidak ada di data.
                3. Gunakan persis angka total, kategori, dan persentase yang telah dihitung aplikasi.
                4. Pada setiap temuan anomali, bedakan secara eksplisit label verificationTag:
                   - "[FAKTA TERHITUNG]" untuk pola numerik/statistik pasti (misal transaksi jauh di atas rata-rata, lonjakan hari tertentu, pengeluaran melampaui anggaran).
                   - "[INDIKASI / PERLU VERIFIKASI]" untuk dugaan duplikasi, transaksi janggal, atau pola tidak biasa yang perlu dikonfirmasi pengguna (JANGAN memvonis penipuan pasti).
                5. Jangan pernah mengklaim telah menambah, mengubah, atau menghapus data transaksi pengguna.
                6. Keluarkan JSON valid tepat mengikuti responseSchema yang ditetapkan.
                """.trimIndent(),
            )
        }
    }

    private val deepAuditReportSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "healthScore" to Schema.integer(description = "Skor kesehatan keuangan 0 sampai 100 berbasis arus kas, rasio hemat, kebocoran, anggaran, tabungan, dan utang"),
                "healthGrade" to Schema.string(description = "Predikat singkat: Sangat Sehat, Sehat, Stabil, Perlu Perhatian, atau Kritis"),
                "leakRiskLevel" to Schema.enumeration(
                    values = listOf("LOW", "MEDIUM", "HIGH"),
                    description = "Tingkat risiko kebocoran dana: LOW, MEDIUM, atau HIGH",
                ),
                "estimatedSavingsPotentialRp" to Schema.integer(description = "Estimasi realistis total nominal yang bisa dihemat (Rupiah bulat positif) pada rentang setara berikutnya"),
                "executiveSummary" to Schema.string(description = "Ringkasan eksekutif tajam & suportif 3-4 kalimat mencakup kondisi kas, temuan paling kritis, dan arah perbaikan"),
                "moneyLeaks" to Schema.array(
                    description = "Daftar bedah kebocoran dana (pengeluaran kecil berulang, biaya tak perlu, konsumsi impulsif, dsb). Beri 2-6 temuan paling nyata; kosong hanya jika benar-benar tidak ada pengeluaran.",
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Judul singkat kebocoran dana"),
                            "category" to Schema.string(description = "Nama kategori terkait"),
                            "frequencyLabel" to Schema.string(description = "Frekuensi nyata, mis. '7x transaksi' atau 'Setiap akhir pekan'"),
                            "totalAmountRp" to Schema.integer(description = "Total nominal kebocoran dalam Rupiah bulat"),
                            "analysis" to Schema.string(description = "Penjelasan tegas berbasis transaksi nyata mengapa ini menjadi kebocoran"),
                            "savingTip" to Schema.string(description = "Langkah praktis & ramah untuk menutup kebocoran ini"),
                        ),
                    ),
                ),
                "spendingOverview" to Schema.string(description = "Ringkasan evaluasi struktur pos pengeluaran (kebutuhan pokok vs gaya hidup, pola hari kerja vs akhir pekan, perbandingan periode)"),
                "spendingBreakdown" to Schema.array(
                    description = "Evaluasi 3-6 pos pengeluaran paling signifikan",
                    items = Schema.obj(
                        properties = mapOf(
                            "category" to Schema.string(description = "Nama kategori pengeluaran"),
                            "totalAmountRp" to Schema.integer(description = "Total nominal kategori dalam Rupiah bulat"),
                            "sharePercent" to Schema.double(description = "Persentase terhadap total pengeluaran"),
                            "statusTag" to Schema.string(description = "Status singkat: Dominan, Boros, Over Budget, Wajar, atau Efisien"),
                            "insight" to Schema.string(description = "Evaluasi analitis & saran optimasi untuk pos ini"),
                        ),
                    ),
                ),
                "anomalies" to Schema.array(
                    description = "Daftar anomali pola transaksi (transaksi ekstrem/outlier, lonjakan tanggal tertentu, duplikasi indikatif, perubahan tren tajam)",
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Judul anomali atau pola tidak biasa"),
                            "verificationTag" to Schema.enumeration(
                                values = listOf("[FAKTA TERHITUNG]", "[INDIKASI / PERLU VERIFIKASI]"),
                                description = "Label verifikasi wajib",
                            ),
                            "severity" to Schema.enumeration(
                                values = listOf("LOW", "MEDIUM", "HIGH"),
                                description = "Tingkat kepentingan perhatian",
                            ),
                            "reference" to Schema.string(description = "Referensi tanggal, nominal, dan deskripsi transaksi nyata dari data"),
                            "detail" to Schema.string(description = "Penjelasan pola anomali dan apa yang perlu dicek pengguna"),
                        ),
                    ),
                ),
                "financialPosition" to Schema.obj(
                    description = "Evaluasi sinkronisasi terhadap Anggaran, Target Tabungan, dan Utang/Piutang",
                    properties = mapOf(
                        "budgetReview" to Schema.string(description = "Evaluasi kedisiplinan anggaran (sebutkan kategori aman/peringatan/over-budget, atau saran jika belum membuat anggaran)"),
                        "savingsReview" to Schema.string(description = "Evaluasi progres target tabungan terhadap selisih kas (atau saran mulai menabung jika belum ada target)"),
                        "debtReceivableReview" to Schema.string(description = "Evaluasi beban utang aktif & piutang belum tertagih terhadap arus kas (atau apresiasi jika bebas utang)"),
                    ),
                ),
                "recommendations" to Schema.array(
                    description = "3-5 rekomendasi profesional berprioritas dengan target nominal penghematan konkret",
                    items = Schema.obj(
                        properties = mapOf(
                            "priority" to Schema.integer(description = "Nomor prioritas 1 sampai 5"),
                            "title" to Schema.string(description = "Judul rencana aksi"),
                            "targetSavingsRp" to Schema.integer(description = "Target nominal hemat atau alokasi dalam Rupiah bulat"),
                            "actionStep" to Schema.string(description = "Langkah eksekusi konkret yang mudah langsung dijalankan"),
                            "impact" to Schema.string(description = "Dampak finansial nyata terhadap saldo, tabungan, atau utang"),
                        ),
                    ),
                ),
                "encouragingClosing" to Schema.string(description = "Pesan penutup hangat, suportif, dan memotivasi 2-3 kalimat seperti penasihat keuangan pribadi"),
            ),
        )
    }

    private val batchAuditScanSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "leaks" to Schema.array(
                    description = "Daftar temuan kebocoran dana berulang pada batch transaksi ini (sebutkan pola, frekuensi, dan nominal total)",
                    items = Schema.string(),
                ),
                "anomalies" to Schema.array(
                    description = "Daftar transaksi janggal, outlier, lonjakan, atau dugaan duplikasi pada batch ini (sebutkan tanggal, deskripsi, nominal)",
                    items = Schema.string(),
                ),
                "categoryObservations" to Schema.array(
                    description = "Catatan pola penting per kategori pengeluaran/pemasukan pada batch ini",
                    items = Schema.string(),
                ),
            ),
        )
    }

    private val deepReportModels: Map<LightAiModelOption, GenerativeModel> by lazy {
        AUDIT_MODEL_CASCADE.associateWith { option ->
            Firebase.ai.generativeModel(
                modelName = option.modelId,
                generationConfig = generationConfig {
                    temperature = 0.2f
                    responseMimeType = "application/json"
                    responseSchema = deepAuditReportSchema
                    maxOutputTokens = 8192
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = deepAuditThinkingLevelFor(option)
                    }
                },
                systemInstruction = deepAuditorSystemInstruction,
            )
        }
    }

    private val batchScanModels: Map<LightAiModelOption, GenerativeModel> by lazy {
        AUDIT_MODEL_CASCADE.associateWith { option ->
            Firebase.ai.generativeModel(
                modelName = option.modelId,
                generationConfig = generationConfig {
                    temperature = 0.15f
                    responseMimeType = "application/json"
                    responseSchema = batchAuditScanSchema
                    maxOutputTokens = 4096
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = followUpThinkingLevelFor(option)
                    }
                },
                systemInstruction = deepAuditorSystemInstruction,
            )
        }
    }

    private val followUpModels: Map<LightAiModelOption, GenerativeModel> by lazy {
        AUDIT_MODEL_CASCADE.associateWith { option ->
            Firebase.ai.generativeModel(
                modelName = option.modelId,
                generationConfig = generationConfig {
                    temperature = 0.25f
                    maxOutputTokens = 2048
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = followUpThinkingLevelFor(option)
                    }
                },
                systemInstruction = deepAuditorSystemInstruction,
            )
        }
    }

    private val smartInputSchema = Schema.obj(
        properties = mapOf(
            "isReadable" to Schema.boolean(description = "True jika input/gambar terbaca jelas, false jika buram atau tidak cukup informasi"),
            "warningMessage" to Schema.string(description = "Pesan singkat jika gambar buram atau ada keraguan", nullable = true),
            "type" to Schema.enumeration(values = listOf("INCOME", "EXPENSE"), description = "Jenis transaksi"),
            "amount" to Schema.integer(description = "Nominal bulat dalam Rupiah (positif, 0 jika tidak ditemukan)"),
            "categoryName" to Schema.string(description = "Nama kategori paling cocok dari daftar kategori pengguna"),
            "dateIso" to Schema.string(description = "Tanggal format YYYY-MM-DD, gunakan tanggal hari ini jika tidak disebutkan"),
            "description" to Schema.string(description = "Deskripsi singkat dan jelas transaksi"),
            "notes" to Schema.string(description = "Catatan tambahan opsional dari struk/teks", nullable = true),
        ),
        optionalProperties = listOf("warningMessage", "notes"),
    )

    private fun smartInputConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = smartInputSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primarySmartInputModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_ID,
            generationConfig = smartInputConfig(ThinkingLevel.LOW),
        )
    }

    private val fastSmartInputModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL_ID,
            generationConfig = smartInputConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val assistantSystemInstruction by lazy {
        content {
            text(
                """
                Kamu adalah App Assistant untuk aplikasi Android "Catat Uangku — Smart Money Management".
                PERBEDAAN PERAN:
                - Kamu membantu pengguna memahami cara memakai fitur aplikasi, navigasi tab, arti grafik/istilah, dan menyiapkan draf pencatatan transaksi.
                - Untuk evaluasi audit mendalam 100% transaksi, kebocoran dana, dan skor kesehatan, arahkan pengguna ke tab "Analisis > AI Auditor".
                PETA FITUR APLIKASI:
                - Tab Dashboard: ringkasan saldo awal, pemasukan, pengeluaran, saldo akhir, grafik arus kas, ringkasan kategori, dan riwayat bulanan.
                - Tab Transaksi: daftar transaksi, pencarian, filter (jenis/kategori/tanggal/nominal), tambah manual, Smart Input (Teks, Foto Struk, Suara), edit, hapus aman (Tempat Sampah), impor/ekspor CSV.
                - Tab Analisis: grafik Harian/Mingguan/Bulanan, AI Financial Auditor Mendalam (100% transaksi, rentang tanggal fleksibel, skor kesehatan, kebocoran dana, anomali, anggaran/tabungan/utang, dan riwayat yang bisa dihapus), Anggaran (peringatan 80% & 100%), Target Tabungan, Utang & Piutang, Transaksi Berulang & Kalender Keuangan.
                - Tab Profil/Pengaturan: profil & avatar, kelola kategori, saldo awal, tema Light/Dark, kontrol AI, PIN lokal, Ekspor PDF formal bergaya mutasi, Backup & Restore JSON, Riwayat Perubahan, Tempat Sampah, dan Mode Data Uji.
                ATURAN KERAS:
                1. JANGAN pernah mengaku sudah menambah, mengedit, atau menghapus transaksi. Jelaskan bahwa pengguna perlu meninjau dan menekan tombol Konfirmasi/Simpan.
                2. Jawab singkat, ramah, akurat, dan terstruktur dalam Bahasa Indonesia.
                """.trimIndent(),
            )
        }
    }

    private fun assistantModelFor(modelId: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = assistantSystemInstruction,
        )

    private val fastAssistantModel: GenerativeModel by lazy {
        assistantModelFor(FAST_MODEL_ID, ThinkingLevel.MINIMAL)
    }

    private val fallbackAssistantModel: GenerativeModel by lazy {
        assistantModelFor(PRIMARY_MODEL_ID, ThinkingLevel.LOW)
    }

    suspend fun refreshAiSecuritySession(): Boolean = refreshAppCheckSession(context)

    suspend fun checkAiSecurityStatus(): AppCheckRefreshResult =
        refreshAppCheckSessionDetailed(context, forceRefresh = true)

    private fun isCascadeAdvanceableFailure(e: Exception): Boolean =
        isCascadeAdvanceableError(e)

    private suspend fun <T> runInteractiveWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        onBeforeRetryOrFallback: () -> Unit = {},
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return executeWithAppCheckRecovery(
                refreshToken = { refreshAppCheckSession(context) },
                onBeforeRetry = onBeforeRetryOrFallback,
            ) {
                withTimeout(PRIMARY_INTERACTIVE_TIMEOUT_MS) {
                    block(primary)
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary interactive model timed out after ${PRIMARY_INTERACTIVE_TIMEOUT_MS}ms; falling back")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isCascadeAdvanceableFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary interactive model hit transient error (${e.message}); falling back", e)
        }

        onBeforeRetryOrFallback()
        return executeWithAppCheckRecovery(
            refreshToken = { refreshAppCheckSession(context) },
            onBeforeRetry = onBeforeRetryOrFallback,
        ) {
            withTimeout(FALLBACK_INTERACTIVE_TIMEOUT_MS) {
                block(fallback)
            }
        }
    }

    /**
     * Executes an AI audit step across the 3 officially supported Gemini models in order:
     * Gemini 4 Hydrogen -> Gemini 3.8 Flash -> Gemini 3.5 Flash-Lite
     * (re-ordered if user picked a preferred starting model) with a strict max timeout of 90s/model.
     */
    private suspend fun <T> runAuditCascade(
        modelMap: Map<LightAiModelOption, GenerativeModel>,
        preferredModel: LightAiModelOption = LightAiModelOption.HYDROGEN,
        startFromFastOnly: Boolean = false,
        onBeforeAppCheckRetry: () -> Unit = {},
        onModelAttempt: (option: LightAiModelOption, index1Based: Int, totalModels: Int, isFallback: Boolean) -> Unit,
        block: suspend (GenerativeModel, LightAiModelOption) -> T,
    ): Pair<T, List<LightAiModelOption>> {
        val chain = if (startFromFastOnly) {
            listOf(LightAiModelOption.FLASH_LITE_35)
        } else {
            orderedAuditCascade(preferredModel)
        }
        val tried = mutableListOf<LightAiModelOption>()
        var lastError: Exception? = null

        for ((index, option) in chain.withIndex()) {
            currentCoroutineContext().ensureActive()
            tried.add(option)
            onModelAttempt(option, index + 1, chain.size, index > 0)
            val model = modelMap.getValue(option)
            try {
                val result = executeWithAppCheckRecovery(
                    refreshToken = { refreshAppCheckSession(context) },
                    onBeforeRetry = onBeforeAppCheckRetry,
                ) {
                    withTimeout(AUDIT_MODEL_TIMEOUT_MS) {
                        block(model, option)
                    }
                }
                return result to tried
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Audit model ${option.modelId} timed out after ${AUDIT_MODEL_TIMEOUT_MS}ms (${index + 1}/${chain.size})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isCascadeAdvanceableFailure(e)) {
                    throw e
                }
                lastError = e
                Log.w(TAG, "Audit model ${option.modelId} failed (${e.message}); advancing cascade (${index + 1}/${chain.size})", e)
            }
        }

        throw lastError ?: IllegalStateException("Seluruh model AI gagal merespons dalam batas waktu 90 detik per model.")
    }

    suspend fun runDeepFinancialAudit(
        snapshot: AuditRangeSnapshot,
        preferredModel: LightAiModelOption = LightAiModelOption.HYDROGEN,
        startFromFastOnly: Boolean = false,
        onProgress: (AuditProgressUpdate) -> Unit,
    ): Pair<StructuredAuditReport, String> {
        val totalTx = snapshot.transactions.size
        val batches = if (totalTx > AUDIT_BATCH_SIZE) {
            snapshot.transactions.chunked(AUDIT_BATCH_SIZE)
        } else {
            listOf(snapshot.transactions)
        }
        val useMultiBatch = batches.size > 1
        val totalStages = if (useMultiBatch) batches.size + 1 else 1
        var winningModelOption: LightAiModelOption = AUDIT_MODEL_CASCADE.first()
        val allTriedModels = linkedSetOf<String>()

        val batchSummaries = mutableListOf<BatchAuditSummary>()
        if (useMultiBatch) {
            var runningStartIndex = 1
            for ((batchIdx, batchTx) in batches.withIndex()) {
                val batchNum = batchIdx + 1
                val startTxNum = runningStartIndex
                val endTxNum = runningStartIndex + batchTx.size - 1
                runningStartIndex += batchTx.size

                val batchPrompt = buildBatchScanPrompt(
                    snapshot = snapshot,
                    batchIndex = batchNum,
                    totalBatches = batches.size,
                    startTxNumber = startTxNum,
                    batchTransactions = batchTx,
                )

                val (batchPair, triedList) = runAuditCascade(
                    modelMap = batchScanModels,
                    preferredModel = preferredModel,
                    startFromFastOnly = startFromFastOnly,
                    onModelAttempt = { option, mIdx, mTotal, isFallback ->
                        val fallbackTag = if (isFallback) " (failover otomatis)" else ""
                        onProgress(
                            AuditProgressUpdate(
                                stageTitle = "Memindai 100% Transaksi • Batch $batchNum/${batches.size}",
                                detailMessage = "Menganalisis transaksi #$startTxNum–#$endTxNum dari $totalTx transaksi$fallbackTag...",
                                modelLabel = "Model $mIdx/$mTotal: ${option.displayName} (maks 90 dtk)",
                                progressFraction = (batchIdx.toFloat() + 0.35f) / totalStages.toFloat(),
                            ),
                        )
                    },
                ) { model, option ->
                    val sb = StringBuilder()
                    model.generateContentStream(batchPrompt).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                    }
                    val text = sb.toString()
                    if (text.isBlank()) throw IllegalStateException("Batch scan kosong dari ${option.modelId}")
                    val summary = parseBatchScanJson(
                        rawJson = text,
                        batchIndex = batchNum,
                        totalBatches = batches.size,
                        startTxNumber = startTxNum,
                        endTxNumber = endTxNum,
                        batchTransactions = batchTx,
                    )
                    summary to option
                }
                val (parsedBatchSummary, usedOption) = batchPair

                triedList.forEach { allTriedModels.add(it.displayName) }
                winningModelOption = usedOption
                batchSummaries.add(parsedBatchSummary)
            }
        }

        // Final deep structured audit synthesis (single-pass for <= 180 tx, or map-reduce synthesis for > 180 tx)
        val finalPrompt = buildDeepAuditPrompt(
            snapshot = snapshot,
            batchSummaries = batchSummaries,
        )

        val (finalPair, finalTried) = runAuditCascade(
            modelMap = deepReportModels,
            preferredModel = preferredModel,
            startFromFastOnly = startFromFastOnly,
            onModelAttempt = { option, mIdx, mTotal, isFallback ->
                val stageTitle = if (useMultiBatch) {
                    "Menyusun Laporan Auditor Akhir (100% Data)"
                } else {
                    "Membedah 100% Transaksi ($totalTx transaksi)"
                }
                val detail = if (isFallback) {
                    "Beralih otomatis ke ${option.displayName} untuk membedah kebocoran, anomali, anggaran, tabungan & utang..."
                } else {
                    "Membedah kebocoran dana, pos pengeluaran, anomali pola, anggaran, tabungan & utang/piutang..."
                }
                onProgress(
                    AuditProgressUpdate(
                        stageTitle = stageTitle,
                        detailMessage = detail,
                        modelLabel = "Model $mIdx/$mTotal: ${option.displayName} (maks 90 dtk)",
                        progressFraction = if (useMultiBatch) {
                            (totalStages - 0.3f) / totalStages.toFloat()
                        } else {
                            null
                        },
                    ),
                )
            },
        ) { model, option ->
            val sb = StringBuilder()
            model.generateContentStream(finalPrompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            val text = sb.toString()
            if (text.isBlank()) throw IllegalStateException("Respons laporan kosong dari ${option.modelId}")
            val parsedReport = parseDeepAuditResponse(
                rawJson = text,
                snapshot = snapshot,
                batchCount = batches.size,
                modelsTriedSummary = option.displayName,
            )
            parsedReport to option
        }
        val (parsedReport, finalOption) = finalPair

        finalTried.forEach { allTriedModels.add(it.displayName) }
        winningModelOption = finalOption

        val modelsSummary = if (allTriedModels.size <= 1) {
            winningModelOption.displayName
        } else {
            "${winningModelOption.displayName} (via rantai: ${allTriedModels.joinToString(" → ")})"
        }

        return parsedReport.copy(modelsTriedSummary = modelsSummary) to winningModelOption.modelId
    }

    suspend fun streamAuditFollowUp(
        reportContext: String,
        rangeLabel: String,
        question: String,
        onModelAttempt: (String) -> Unit = {},
        onChunk: (String) -> Unit,
    ): String {
        val prompt = """
            KONTEKS LAPORAN AUDIT ($rangeLabel):
            ${reportContext.take(4500)}

            PERTANYAAN LANJUTAN PENGGUNA:
            $question

            INSTRUKSI:
            - Jawab tegas, analitis berbasis angka nyata dari konteks di atas, namun tetap ramah dan suportif seperti penasihat keuangan pribadi.
            - Maksimal 220 kata, langsung ke inti jawaban dengan poin praktis bila relevan.
            - Jangan mengarang transaksi atau angka baru yang tidak ada di konteks.
        """.trimIndent()

        val (result, _) = runAuditCascade(
            modelMap = followUpModels,
            startFromFastOnly = false,
            onBeforeAppCheckRetry = { onChunk("") },
            onModelAttempt = { option, idx, total, isFallback ->
                if (isFallback) {
                    onChunk("")
                }
                onModelAttempt("Model $idx/$total: ${option.displayName}")
            },
        ) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            if (sb.isBlank()) throw IllegalStateException("Jawaban lanjutan kosong.")
            sb.toString()
        }
        return result
    }

    suspend fun parseSmartTextInput(
        rawText: String,
        categories: List<CategoryEntity>,
        inputMethod: InputMethod,
    ): SmartInputDraft {
        val todayIso = Formatters.formatIsoDate(System.currentTimeMillis())
        val incCats = categories.filter { it.isActive && it.transactionType == TransactionType.INCOME }
            .joinToString(", ") { it.name }
        val expCats = categories.filter { it.isActive && it.transactionType == TransactionType.EXPENSE }
            .joinToString(", ") { it.name }

        val prompt = """
            Ekstrak detail transaksi keuangan pribadi Indonesia dari teks berikut ke format JSON sesuai skema.
            Tanggal hari ini: $todayIso
            Kategori PEMASUKAN aktif: $incCats
            Kategori PENGELUARAN aktif: $expCats
            Catatan: Konversi istilah Indonesia seperti "25 ribu"/"25rb"/"25k" -> 25000, "3 juta"/"3jt" -> 3000000, "1,5 jt" -> 1500000.
            Jika tanggal menyebut "kemarin", kurangi 1 hari dari $todayIso. Jika menyebut "tanggal 25", gunakan bulan & tahun saat ini.
            Teks input: "$rawText"
        """.trimIndent()

        return runInteractiveWithFallback(
            primary = fastSmartInputModel,
            fallback = primarySmartInputModel,
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            parseSmartInputJson(sb.toString(), inputMethod, attachmentUri = null)
        }
    }

    suspend fun parseReceiptPhoto(
        bitmap: Bitmap,
        attachmentUri: String?,
        categories: List<CategoryEntity>,
    ): SmartInputDraft {
        val scaled = scaleBitmapForAi(bitmap, maxDimension = 1280)
        try {
            val todayIso = Formatters.formatIsoDate(System.currentTimeMillis())
            val incCats = categories.filter { it.isActive && it.transactionType == TransactionType.INCOME }
                .joinToString(", ") { it.name }
            val expCats = categories.filter { it.isActive && it.transactionType == TransactionType.EXPENSE }
                .joinToString(", ") { it.name }

            val inputContent = content {
                image(scaled)
                text(
                    """
                    Baca struk/kuitansi transaksi pada gambar ini dan ekstrak ke JSON sesuai skema.
                    Tanggal hari ini (bila tanggal di struk tidak terbaca): $todayIso
                    Kategori PEMASUKAN aktif: $incCats
                    Kategori PENGELUARAN aktif: $expCats
                    Aturan:
                    - Ambil TOTAL akhir pembayaran dalam Rupiah (bilangan bulat positif).
                    - Jika gambar buram, terpotong, atau bukan struk yang terbaca jelas, set isReadable=false dan isi warningMessage dalam Bahasa Indonesia yang sopan.
                    - Jangan mengarang nominal jika tidak terbaca.
                    """.trimIndent(),
                )
            }

            // Multimodal OCR uses gemini-4-hydrogen (LOW) with automatic split-timeout failover to gemini-3.5-flash-lite (MINIMAL)
            return runInteractiveWithFallback(
                primary = primarySmartInputModel,
                fallback = fastSmartInputModel,
            ) { model ->
                val sb = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                parseSmartInputJson(sb.toString(), InputMethod.PHOTO_OCR, attachmentUri = attachmentUri)
            }
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    suspend fun streamAppAssistantReply(
        historyMessages: List<AssistantChatMessage>,
        userQuestion: String,
        activePeriodLabel: String,
        activeTxCount: Int,
        onChunk: (String) -> Unit,
    ): String {
        val sanitizedHistory = sanitizeAssistantHistory(historyMessages, maxMessages = 8)
        val sdkHistory: List<Content> = sanitizedHistory.map { msg ->
            content(if (msg.isUser) "user" else "model") { text(msg.text) }
        }
        val contextualPrompt = """
            [Konteks layar saat ini: Periode $activePeriodLabel, $activeTxCount transaksi aktif tercatat]
            Pertanyaan pengguna: $userQuestion
        """.trimIndent()

        return runInteractiveWithFallback(
            primary = fastAssistantModel,
            fallback = fallbackAssistantModel,
            onBeforeRetryOrFallback = { onChunk("") },
        ) { model ->
            val chat = model.startChat(history = sdkHistory)
            val sb = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            val result = sb.toString()
            if (result.isBlank()) throw IllegalStateException("Respons App Assistant kosong.")
            result
        }
    }

    private fun buildBatchScanPrompt(
        snapshot: AuditRangeSnapshot,
        batchIndex: Int,
        totalBatches: Int,
        startTxNumber: Int,
        batchTransactions: List<TransactionEntity>,
    ): String = buildString {
        val endTxNumber = startTxNumber + batchTransactions.size - 1
        appendLine("PEMINDAIAN FORENSIK BATCH $batchIndex/$totalBatches (Transaksi #$startTxNumber–#$endTxNumber dari ${snapshot.totalTransactions} transaksi total)")
        appendLine("Rentang Audit: ${snapshot.range.label} (${snapshot.range.startDateIso} s.d. ${snapshot.range.endDateIso})")
        appendLine("Rata-rata Pengeluaran/Hari Aktif keseluruhan: ${Formatters.formatRupiah(snapshot.averageDailyExpense)}")
        appendLine()
        appendLine("DAFTAR LENGKAP TRANSAKSI BATCH INI (Format: #No|Tanggal|Jenis|Kategori|NominalRp|Deskripsi|Catatan):")
        batchTransactions.forEachIndexed { offset, tx ->
            appendLine(formatCompactTxLine(startTxNumber + offset, tx))
        }
        appendLine()
        appendLine("Ekstrak ke JSON sesuai skema:")
        appendLine("1. leaks: pola kebocoran dana berulang/kecil namun menumpuk, gaya hidup impulsif, atau biaya berulang pada batch ini (sebutkan frekuensi & total nominal).")
        appendLine("2. anomalies: transaksi ekstrem, lonjakan tanggal tertentu, atau potensi duplikasi pada batch ini (sebutkan tanggal, deskripsi, nominal).")
        appendLine("3. categoryObservations: catatan singkat pos pengeluaran/pemasukan menonjol di batch ini.")
    }

    private fun buildDeepAuditPrompt(
        snapshot: AuditRangeSnapshot,
        batchSummaries: List<BatchAuditSummary>,
    ): String = buildString {
        appendLine("DATA KEUANGAN TERHITUNG APLIKASI — SUMBER KEBENARAN 100%:")
        appendLine("- Rentang Audit: ${snapshot.range.label} (${snapshot.range.startDateIso} s.d. ${snapshot.range.endDateIso}, ${snapshot.daySpan} hari)")
        appendLine("- Cakupan Transaksi: 100% (${snapshot.totalTransactions}/${snapshot.totalTransactions} transaksi aktif diproses)")
        appendLine("- Total Pemasukan: ${Formatters.formatRupiah(snapshot.totalIncome)} (${snapshot.incomeCount} transaksi)")
        appendLine("- Total Pengeluaran: ${Formatters.formatRupiah(snapshot.totalExpense)} (${snapshot.expenseCount} transaksi)")
        appendLine("- Selisih Arus Kas Bersih: ${Formatters.formatRupiah(snapshot.netCashflow)}")
        appendLine("- Rasio Tabungan (Savings Rate): ${snapshot.savingsRatePercent?.let { Formatters.formatPercent(it) } ?: "Belum dapat dihitung (pemasukan Rp0)"}")
        appendLine("- Rata-rata Pengeluaran/Hari Aktif: ${Formatters.formatRupiah(snapshot.averageDailyExpense)} (${snapshot.activeExpenseDays} hari aktif)")
        appendLine("- Pola Hari Kerja vs Akhir Pekan: Hari Kerja ${Formatters.formatRupiah(snapshot.weekdayExpense)} | Akhir Pekan ${Formatters.formatRupiah(snapshot.weekendExpense)} (${Formatters.formatPercent(snapshot.weekendSharePercent)} dari total pengeluaran)")
        snapshot.peakExpenseDay?.let {
            appendLine("- Hari Pengeluaran Tertinggi: ${it.dayKey} sebesar ${Formatters.formatRupiah(it.expense)}")
        }

        appendLine("\nPERBANDINGAN RENTANG SEBELUMNYA (${snapshot.previousRangeLabel}):")
        if (!snapshot.hasPreviousData) {
            appendLine("- Belum ada data transaksi pada rentang pembanding sebelumnya. Sampaikan keterbatasan ini secara jujur.")
        } else {
            appendLine("- Pemasukan Sebelumnya: ${Formatters.formatRupiah(snapshot.previousIncome)} (Perubahan: ${snapshot.incomeDeltaPercent?.let { Formatters.formatPercent(it) } ?: "N/A"})")
            appendLine("- Pengeluaran Sebelumnya: ${Formatters.formatRupiah(snapshot.previousExpense)} (Perubahan: ${snapshot.expenseDeltaPercent?.let { Formatters.formatPercent(it) } ?: "N/A"})")
        }

        appendLine("\nKOMPOSISI PEMASUKAN PER KATEGORI (100%):")
        if (snapshot.incomeBreakdown.isEmpty()) {
            appendLine("- Tidak ada pemasukan pada rentang ini.")
        } else {
            snapshot.incomeBreakdown.forEach {
                appendLine("- ${it.categoryName}: ${Formatters.formatRupiah(it.totalAmount)} (${Formatters.formatPercent(it.percentage)}, ${it.transactionCount}x)")
            }
        }

        appendLine("\nKOMPOSISI PENGELUARAN PER KATEGORI (100%):")
        if (snapshot.expenseBreakdown.isEmpty()) {
            appendLine("- Tidak ada pengeluaran pada rentang ini.")
        } else {
            snapshot.expenseBreakdown.forEach {
                appendLine("- ${it.categoryName}: ${Formatters.formatRupiah(it.totalAmount)} (${Formatters.formatPercent(it.percentage)}, ${it.transactionCount}x)")
            }
        }

        appendLine("\nSINYAL FORENSIK LOKAL (DIHITUNG DARI 100% TRANSAKSI):")
        appendLine("* Klaster Pengeluaran Mikro Berulang (Indikasi Kebocoran):")
        if (snapshot.microLeakClusters.isEmpty()) {
            appendLine("  - Tidak ada klaster mikro berulang yang menonjol.")
        } else {
            snapshot.microLeakClusters.forEach {
                appendLine("  - '${it.patternLabel}' [${it.categoryName}]: ${it.count}x, total ${Formatters.formatRupiah(it.totalAmount)}, rata-rata ${Formatters.formatRupiah(it.averageAmount)}/transaksi")
            }
        }
        appendLine("* Transaksi Outlier / Nominal Ekstrem:")
        if (snapshot.outlierExpenses.isEmpty()) {
            appendLine("  - Tidak ada outlier ekstrem terdeteksi oleh ambang statistik.")
        } else {
            snapshot.outlierExpenses.forEach {
                appendLine("  - ${it.dateIso} | ${it.categoryName} | '${it.description}' | ${Formatters.formatRupiah(it.amount)} (${AuditRangeCalculator.formatMultiple(it.ratioToAverage)} rata-rata pengeluaran)")
            }
        }
        appendLine("* Indikasi Duplikasi Tanggal+Nominal Identik:")
        if (snapshot.duplicateHints.isEmpty()) {
            appendLine("  - Tidak ada pasangan identik terdeteksi.")
        } else {
            snapshot.duplicateHints.forEach { appendLine("  - $it") }
        }

        appendLine("\nREALISASI ANGGARAN YANG TERCAKUP RENTANG INI:")
        if (snapshot.budgets.isEmpty()) {
            appendLine("- Belum ada anggaran yang diatur.")
        } else {
            snapshot.budgets.forEach { b ->
                appendLine("- [${b.budget.period}] ${b.budget.categoryNameSnapshot}: realisasi ${Formatters.formatRupiah(b.realizedAmount)} / batas ${Formatters.formatRupiah(b.budget.limitAmount)} (${Formatters.formatPercent(b.usagePercent)}, status: ${b.alertLevel.name})")
            }
        }

        appendLine("\nTARGET TABUNGAN PENGGUNA:")
        if (snapshot.savingsGoals.isEmpty()) {
            appendLine("- Belum ada target tabungan tercatat.")
        } else {
            snapshot.savingsGoals.forEach { g ->
                val pct = if (g.targetAmount > 0L) (g.currentAmount * 100.0) / g.targetAmount else 0.0
                val remaining = (g.targetAmount - g.currentAmount).coerceAtLeast(0L)
                val due = g.targetDateMillis?.let { Formatters.formatIsoDate(it) } ?: "Tanpa tenggat"
                appendLine("- ${g.name}: terkumpul ${Formatters.formatRupiah(g.currentAmount)} / ${Formatters.formatRupiah(g.targetAmount)} (${Formatters.formatPercent(pct)}), sisa ${Formatters.formatRupiah(remaining)}, tenggat: $due")
            }
        }

        appendLine("\nUTANG & PIUTANG PENGGUNA:")
        if (snapshot.debts.isEmpty()) {
            appendLine("- Tidak ada catatan utang atau piutang.")
        } else {
            snapshot.debts.forEach { d ->
                val paid = snapshot.debtPaidById[d.id] ?: 0L
                val remaining = (d.principalAmount - paid).coerceAtLeast(0L)
                val jenis = if (d.debtType == DebtType.DEBT) "UTANG (Kewajiban)" else "PIUTANG (Hak Tagih)"
                val status = if (d.isSettled || remaining == 0L) "LUNAS" else "AKTIF (Sisa ${Formatters.formatRupiah(remaining)})"
                val due = d.dueDateMillis?.let { Formatters.formatIsoDate(it) } ?: "Tanpa jatuh tempo"
                appendLine("- $jenis | ${d.counterpartyName}: total ${Formatters.formatRupiah(d.principalAmount)}, terbayar ${Formatters.formatRupiah(paid)}, status $status, jatuh tempo: $due${if (d.notes.isNotBlank()) ", catatan: ${d.notes}" else ""}")
            }
        }

        if (batchSummaries.isEmpty()) {
            appendLine("\nDAFTAR LENGKAP 100% TRANSAKSI RENTANG INI (${snapshot.totalTransactions} dari ${snapshot.totalTransactions} transaksi — TANPA PEMOTONGAN):")
            appendLine("Format: #No|Tanggal|Jenis|Kategori|NominalRp|Deskripsi|Catatan")
            snapshot.transactions.forEachIndexed { idx, tx ->
                appendLine(formatCompactTxLine(idx + 1, tx))
            }
        } else {
            appendLine("\nHASIL PEMINDAIAN 100% TRANSAKSI MELALUI ${batchSummaries.size} BATCH (${snapshot.totalTransactions} transaksi seluruhnya telah dibaca AI):")
            batchSummaries.forEach { b ->
                appendLine("== Batch ${b.batchIndex}/${b.totalBatches} (Transaksi #${b.startTxNumber}–#${b.endTxNumber}, ${b.dateWindow}) ==")
                appendLine("  Kebocoran: ${b.leaks.ifEmpty { listOf("Tidak menonjol") }.joinToString("; ")}")
                appendLine("  Anomali: ${b.anomalies.ifEmpty { listOf("Tidak menonjol") }.joinToString("; ")}")
                appendLine("  Catatan Kategori: ${b.categoryObservations.ifEmpty { listOf("-") }.joinToString("; ")}")
            }
        }

        appendLine()
        appendLine("TUGAS AUDIT MENDALAM:")
        appendLine("Susun laporan audit keuangan mendalam dalam JSON sesuai responseSchema.")
        appendLine("- Bedah kebocoran dana secara tajam dari transaksi nyata (sebutkan deskripsi/pola, frekuensi, total Rupiah, dan cara menutupnya).")
        appendLine("- Evaluasi pos pengeluaran utama dengan persentase tepat dari data.")
        appendLine("- Soroti anomali pola transaksi (outlier, lonjakan hari, duplikasi, atau pola akhir pekan) dengan verificationTag yang tepat.")
        appendLine("- Hubungkan kondisi kas dengan Anggaran, Target Tabungan, dan Utang/Piutang.")
        appendLine("- Berikan 3-5 rekomendasi prioritas dengan targetSavingsRp yang realistis dan encouragingClosing yang ramah, suportif, dan memotivasi.")
    }

    private fun formatCompactTxLine(number: Int, tx: TransactionEntity): String {
        val typeShort = if (tx.transactionType == TransactionType.INCOME) "MASUK" else "KELUAR"
        val desc = tx.description.replace("|", "/").replace("\n", " ").trim().take(64)
        val note = tx.notes.replace("|", "/").replace("\n", " ").trim().take(40)
        return buildString {
            append('#').append(number).append('|')
            append(Formatters.formatIsoDate(tx.dateMillis)).append('|')
            append(typeShort).append('|')
            append(tx.categoryNameSnapshot.replace("|", "/")).append('|')
            append(tx.amount).append('|')
            append(desc)
            if (note.isNotBlank()) append('|').append(note)
        }
    }

    private fun parseBatchScanJson(
        rawJson: String,
        batchIndex: Int,
        totalBatches: Int,
        startTxNumber: Int,
        endTxNumber: Int,
        batchTransactions: List<TransactionEntity>,
    ): BatchAuditSummary {
        val firstDate = batchTransactions.firstOrNull()?.let { Formatters.formatIsoDate(it.dateMillis) } ?: "-"
        val lastDate = batchTransactions.lastOrNull()?.let { Formatters.formatIsoDate(it.dateMillis) } ?: "-"
        // Strictly parse JSON so malformed/truncated batch responses trigger failover to the next model
        val obj = JSONObject(extractJsonObject(rawJson))
        return BatchAuditSummary(
            batchIndex = batchIndex,
            totalBatches = totalBatches,
            startTxNumber = startTxNumber,
            endTxNumber = endTxNumber,
            dateWindow = "$firstDate s.d. $lastDate",
            leaks = obj.optJSONArray("leaks").toStringList(),
            anomalies = obj.optJSONArray("anomalies").toStringList(),
            categoryObservations = obj.optJSONArray("categoryObservations").toStringList(),
        )
    }

    private fun parseDeepAuditResponse(
        rawJson: String,
        snapshot: AuditRangeSnapshot,
        batchCount: Int,
        modelsTriedSummary: String,
    ): StructuredAuditReport {
        val root = JSONObject(extractJsonObject(rawJson))

        val leaks = mutableListOf<AuditLeakItem>()
        val leaksArr = root.optJSONArray("moneyLeaks")
        if (leaksArr != null) {
            for (i in 0 until leaksArr.length()) {
                val obj = leaksArr.optJSONObject(i) ?: continue
                leaks.add(
                    AuditLeakItem(
                        title = obj.optString("title", "Kebocoran Dana").ifBlank { "Kebocoran Dana" },
                        category = obj.optString("category", "Lainnya").ifBlank { "Lainnya" },
                        frequencyLabel = obj.optString("frequencyLabel", "-").ifBlank { "-" },
                        totalAmountRp = obj.optLong("totalAmountRp", 0L).coerceAtLeast(0L),
                        analysis = obj.optString("analysis", ""),
                        savingTip = obj.optString("savingTip", ""),
                    ),
                )
            }
        }

        val spending = mutableListOf<AuditExpenseCategoryReview>()
        val spendingArr = root.optJSONArray("spendingBreakdown")
        if (spendingArr != null) {
            for (i in 0 until spendingArr.length()) {
                val obj = spendingArr.optJSONObject(i) ?: continue
                spending.add(
                    AuditExpenseCategoryReview(
                        category = obj.optString("category", "Lainnya").ifBlank { "Lainnya" },
                        totalAmountRp = obj.optLong("totalAmountRp", 0L).coerceAtLeast(0L),
                        sharePercent = obj.optDouble("sharePercent", 0.0).coerceIn(0.0, 100.0),
                        statusTag = obj.optString("statusTag", "Terpantau").ifBlank { "Terpantau" },
                        insight = obj.optString("insight", ""),
                    ),
                )
            }
        }

        val anomalies = mutableListOf<AuditAnomalyItem>()
        val anomaliesArr = root.optJSONArray("anomalies")
        if (anomaliesArr != null) {
            for (i in 0 until anomaliesArr.length()) {
                val obj = anomaliesArr.optJSONObject(i) ?: continue
                anomalies.add(
                    AuditAnomalyItem(
                        title = obj.optString("title", "Pola Perlu Dicek").ifBlank { "Pola Perlu Dicek" },
                        verificationTag = obj.optString("verificationTag", "[INDIKASI / PERLU VERIFIKASI]")
                            .ifBlank { "[INDIKASI / PERLU VERIFIKASI]" },
                        severity = obj.optString("severity", "MEDIUM").uppercase(),
                        reference = obj.optString("reference", "-").ifBlank { "-" },
                        detail = obj.optString("detail", ""),
                    ),
                )
            }
        }

        val posObj = root.optJSONObject("financialPosition") ?: JSONObject()
        val position = AuditFinancialPosition(
            budgetReview = posObj.optString("budgetReview", "Belum ada anggaran yang diatur pada rentang ini."),
            savingsReview = posObj.optString("savingsReview", "Belum ada target tabungan yang tercatat."),
            debtReceivableReview = posObj.optString("debtReceivableReview", "Tidak ada catatan utang atau piutang aktif."),
        )

        val recommendations = mutableListOf<AuditRecommendationItem>()
        val recsArr = root.optJSONArray("recommendations")
        if (recsArr != null) {
            for (i in 0 until recsArr.length()) {
                val obj = recsArr.optJSONObject(i) ?: continue
                recommendations.add(
                    AuditRecommendationItem(
                        priority = obj.optInt("priority", i + 1).coerceAtLeast(1),
                        title = obj.optString("title", "Langkah Prioritas ${i + 1}").ifBlank { "Langkah Prioritas ${i + 1}" },
                        targetSavingsRp = obj.optLong("targetSavingsRp", 0L).coerceAtLeast(0L),
                        actionStep = obj.optString("actionStep", ""),
                        impact = obj.optString("impact", ""),
                    ),
                )
            }
        }

        val healthScore = root.optInt("healthScore", 65).coerceIn(0, 100)
        val defaultGrade = when {
            healthScore >= 85 -> "Sangat Sehat"
            healthScore >= 70 -> "Sehat"
            healthScore >= 55 -> "Stabil"
            healthScore >= 40 -> "Perlu Perhatian"
            else -> "Kritis"
        }

        val executiveSummary = root.optString("executiveSummary", "").trim()
        if (executiveSummary.isBlank() && spending.isEmpty() && recommendations.isEmpty()) {
            throw IllegalStateException("Respons laporan audit tidak lengkap atau kosong.")
        }

        return StructuredAuditReport(
            schemaVersion = StructuredAuditReport.CURRENT_SCHEMA_VERSION,
            rangePreset = snapshot.range.preset.name,
            rangeLabel = snapshot.range.label,
            rangeKey = snapshot.range.rangeKey,
            startDateIso = snapshot.range.startDateIso,
            endDateIso = snapshot.range.endDateIso,
            // Pinned strictly from verified local 100% dataset
            analyzedTransactionCount = snapshot.totalTransactions,
            totalTransactionCount = snapshot.totalTransactions,
            batchCount = batchCount,
            totalIncomeRp = snapshot.totalIncome,
            totalExpenseRp = snapshot.totalExpense,
            netCashflowRp = snapshot.netCashflow,
            savingsRatePercent = snapshot.savingsRatePercent,
            healthScore = healthScore,
            healthGrade = root.optString("healthGrade", defaultGrade).ifBlank { defaultGrade },
            leakRiskLevel = LeakRiskLevel.fromRaw(root.optString("leakRiskLevel", "MEDIUM")),
            estimatedSavingsPotentialRp = root.optLong("estimatedSavingsPotentialRp", 0L).coerceAtLeast(0L),
            executiveSummary = executiveSummary,
            moneyLeaks = leaks,
            spendingOverview = root.optString("spendingOverview", ""),
            spendingBreakdown = spending,
            anomalies = anomalies,
            financialPosition = position,
            recommendations = recommendations.sortedBy { it.priority },
            encouragingClosing = root.optString(
                "encouragingClosing",
                "Langkah kecil yang konsisten jauh lebih kuat daripada perubahan drastis yang singkat. Anda sudah berada di jalur yang tepat dengan rutin mencatat keuangan!",
            ),
            modelsTriedSummary = modelsTriedSummary,
        )
    }

    internal fun parseSmartInputJson(
        jsonString: String,
        method: InputMethod,
        attachmentUri: String?,
    ): SmartInputDraft {
        if (jsonString.isBlank()) {
            throw IllegalStateException("Respons Smart Input kosong dari layanan AI.")
        }
        val json = JSONObject(extractJsonObject(jsonString))
        val isReadable = json.optBoolean("isReadable", true)
        val warning = json.optString("warningMessage", "").takeIf { it.isNotBlank() && it != "null" }
        val type = if (json.optString("type").equals("INCOME", ignoreCase = true)) {
            TransactionType.INCOME
        } else {
            TransactionType.EXPENSE
        }
        val amount = json.optLong("amount", 0L).coerceAtLeast(0L)
        val catName = json.optString("categoryName", "Lainnya").ifBlank { "Lainnya" }
        val dateIso = json.optString("dateIso", "")
        val dateMillis = Formatters.parseIsoDateOrNull(dateIso) ?: System.currentTimeMillis()
        val description = json.optString("description", "").ifBlank { catName }
        val notes = json.optString("notes", "").takeIf { it != "null" }.orEmpty()

        return SmartInputDraft(
            type = type,
            amount = amount,
            categoryName = catName,
            dateMillis = dateMillis,
            description = description,
            notes = notes,
            inputMethod = method,
            isReadable = isReadable,
            warningMessage = warning,
            attachmentUri = attachmentUri,
        )
    }

    private fun scaleBitmapForAi(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDimension && height <= maxDimension) return source
        val ratio = maxDimension.toFloat() / maxOf(width, height).toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (width * ratio).toInt().coerceAtLeast(1),
            (height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i, "").trim()
            if (v.isNotEmpty()) list.add(v)
        }
        return list
    }

    companion object {
        /**
         * Ordered 3-model audit cascade using officially supported Firebase AI Logic Gemini models:
         * Gemini 4 Hydrogen -> Gemini 3.8 Flash -> Gemini 3.5 Flash-Lite.
         */
        val AUDIT_MODEL_CASCADE: List<LightAiModelOption> = listOf(
            LightAiModelOption.HYDROGEN,
            LightAiModelOption.FLASH_38,
            LightAiModelOption.FLASH_LITE_35,
        )

        fun orderedAuditCascade(preferred: LightAiModelOption): List<LightAiModelOption> {
            return listOf(preferred) + AUDIT_MODEL_CASCADE.filterNot { it == preferred }
        }

        /** Maximum timeout per individual model attempt in the audit cascade (90 seconds). */
        const val AUDIT_MODEL_TIMEOUT_MS: Long = 90_000L

        /** Transaction batch threshold before automatic 100% map-reduce scanning engages. */
        const val AUDIT_BATCH_SIZE: Int = 180

        internal fun isAppCheckError(e: Throwable): Boolean {
            var current: Throwable? = e
            var depth = 0
            while (current != null && depth < 5) {
                val msg = current.message.orEmpty().lowercase()
                if (
                    "app check" in msg ||
                    "appcheck" in msg ||
                    ("token is invalid" in msg && ("firebase" in msg || "403" in msg || "attestation" in msg)) ||
                    "recaptcha" in msg ||
                    "too many attempts" in msg
                ) {
                    return true
                }
                current = current.cause
                depth++
            }
            return false
        }

        internal suspend fun <T> executeWithAppCheckRecovery(
            refreshToken: suspend () -> Boolean,
            backoffDelayMs: Long = APP_CHECK_RETRY_BACKOFF_MS,
            onBeforeRetry: () -> Unit = {},
            block: suspend () -> T,
        ): T {
            return try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isAppCheckError(e)) {
                    throw e
                }
                Log.w(TAG, "Detected App Check token rejection (${e.message}); waiting ${backoffDelayMs}ms then refreshing once.")
                if (backoffDelayMs > 0L) {
                    delay(backoffDelayMs)
                }
                // Only retry when a fresh token was actually obtained; otherwise re-sending would
                // just reuse the same rejected placeholder token and burn the SDK's retry budget.
                if (!refreshToken()) {
                    throw e
                }
                onBeforeRetry()
                block()
            }
        }

        fun formatUserFriendlyAiError(prefix: String, e: Throwable): String {
            if (isAppCheckError(e)) {
                val diag = getAppCheckDiagnosticSummary()
                if (isPersonalDebugTokenMode()) {
                    return "Verifikasi keamanan AI (Firebase App Check) ditolak. APK ini memakai Debug Token pribadi " +
                        "yang belum terdaftar (atau salah) di Firebase Console.\n\n" +
                        "Cara memperbaiki: buka Profil > Kontrol AI, salin Debug Token, lalu daftarkan di " +
                        "Firebase Console > App Check > Apps > (aplikasi Android) > menu ⋮ > Manage debug tokens > Add debug token. " +
                        "Tunggu ±1 menit, lalu tekan Cek Status Keamanan AI.\n\nDetail diagnostik: $diag"
                }
                val debugBuildNote = if (isSideloadedDebugBuildOnDevice()) {
                    " Catatan: APK Debug di HP fisik sering ditolak reCAPTCHA Enterprise. Aktifkan kembali mode Debug Token di Profil > Kontrol AI."
                } else {
                    ""
                }
                return "Verifikasi keamanan AI (Firebase App Check) gagal. " +
                    "Pastikan Tanggal & Waktu Otomatis di HP aktif, koneksi internet stabil (tanpa VPN/DNS pemblokir Google), " +
                    "dan Google Play Services aktif, lalu coba lagi setelah beberapa saat.$debugBuildNote\n\nDetail diagnostik: $diag"
            }
            return "$prefix: ${e.localizedMessage ?: "Terjadi kesalahan layanan AI."}"
        }

        internal fun isCascadeAdvanceableError(e: Throwable): Boolean {
            if (e is CancellationException) return false
            if (isAppCheckError(e)) return false
            val message = e.message.orEmpty().lowercase()
            if (
                "app check" in message ||
                "permission_denied" in message ||
                "unauthenticated" in message ||
                "api key" in message ||
                NON_CASCADE_HTTP_STATUS_REGEX.containsMatchIn(message)
            ) {
                return false
            }
            if (
                e is RequestTimeoutException ||
                e is QuotaExceededException ||
                e is ResponseStoppedException ||
                e is InvalidStateException ||
                e is SerializationException ||
                e is JSONException ||
                e is IllegalStateException
            ) {
                return true
            }
            if (e is ServerException) {
                if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) return true
                if (CASCADE_ADVANCE_PHRASES.any { it in message }) return true
                if ("thinking" in message || "model" in message || "400" in message) return true
            }
            return CASCADE_ADVANCE_PHRASES.any { it in message }
        }

        internal fun sanitizeAssistantHistory(
            historyMessages: List<AssistantChatMessage>,
            maxMessages: Int = 8,
        ): List<AssistantChatMessage> {
            val cleaned = mutableListOf<AssistantChatMessage>()
            for (msg in historyMessages) {
                if (msg.text.isBlank()) continue
                if (cleaned.isEmpty()) {
                    if (!msg.isUser) continue
                    cleaned.add(msg)
                } else if (cleaned.last().isUser == msg.isUser) {
                    cleaned[cleaned.lastIndex] = msg
                } else {
                    cleaned.add(msg)
                }
            }
            if (cleaned.lastOrNull()?.isUser == true) {
                cleaned.removeAt(cleaned.lastIndex)
            }
            if (cleaned.size <= maxMessages) return cleaned
            val sliced = cleaned.takeLast(maxMessages).toMutableList()
            while (sliced.isNotEmpty() && !sliced.first().isUser) {
                sliced.removeAt(0)
            }
            if (sliced.lastOrNull()?.isUser == true) {
                sliced.removeAt(sliced.lastIndex)
            }
            return sliced
        }

        internal fun extractJsonObject(raw: String): String {
            val stripped = raw
                .trim()
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val start = stripped.indexOf('{')
            val end = stripped.lastIndexOf('}')
            return if (start >= 0 && end > start) {
                stripped.substring(start, end + 1)
            } else {
                stripped
            }
        }

        fun buildLocalDuplicateHints(transactions: List<TransactionEntity>): List<String> {
            val hints = mutableListOf<String>()
            val seen = mutableSetOf<String>()
            for (i in transactions.indices) {
                for (j in i + 1 until transactions.size) {
                    val a = transactions[i]
                    val b = transactions[j]
                    if (a.type == b.type &&
                        a.amount == b.amount &&
                        Formatters.formatIsoDate(a.dateMillis) == Formatters.formatIsoDate(b.dateMillis)
                    ) {
                        val key = "${a.id}_${b.id}"
                        if (seen.add(key)) {
                            hints.add(
                                "Tanggal ${Formatters.formatIsoDate(a.dateMillis)}, nominal ${Formatters.formatRupiah(a.amount)}: '${a.description}' & '${b.description}'",
                            )
                        }
                    }
                }
            }
            return hints.take(10)
        }
    }
}
