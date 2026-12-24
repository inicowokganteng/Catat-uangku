package com.example.data.export

import com.example.data.local.CategoryEntity
import com.example.data.local.InputMethod
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import java.util.UUID

data class CsvRawTable(
    val headers: List<String>,
    val rows: List<List<String>>,
)

data class CsvColumnMapping(
    val dateColumn: Int = 0,
    val typeColumn: Int = 1,
    val descriptionColumn: Int = 2,
    val categoryColumn: Int = 3,
    val amountColumn: Int = 4,
    val notesColumn: Int = -1,
)

data class CsvValidatedRow(
    val rowNumber: Int,
    val transaction: TransactionEntity?,
    val errorMessage: String?,
    val isPotentialDuplicate: Boolean,
    val sourceCategory: String,
)

data class CsvImportPreview(
    val validRows: List<CsvValidatedRow>,
    val errorRows: List<CsvValidatedRow>,
    val duplicateCount: Int,
    val unmappedCategories: List<String>,
) {
    val importableTransactions: List<TransactionEntity>
        get() = validRows
            .filter { !it.isPotentialDuplicate }
            .mapNotNull { it.transaction }
}

data class CsvDeduplicationResult(
    val uniqueTransactions: List<TransactionEntity>,
    val skippedDuplicateCount: Int,
)

object CsvCodec {

    fun exportTransactionsToCsv(transactions: List<TransactionEntity>): String {
        val sb = StringBuilder()
        // UTF-8 BOM for Excel compatibility
        sb.append('\uFEFF')
        sb.appendLine("Tanggal,Jenis,Deskripsi,Kategori,Nominal,Catatan,Metode Input")
        val sorted = transactions
            .filter { it.deletedAt == null }
            .sortedWith(compareBy<TransactionEntity> { it.dateMillis }.thenBy { it.createdAt })
        for (tx in sorted) {
            sb.append(escapeCsv(Formatters.formatIsoDate(tx.dateMillis))).append(',')
            sb.append(escapeCsv(tx.transactionType.labelId)).append(',')
            sb.append(escapeCsv(tx.description)).append(',')
            sb.append(escapeCsv(tx.categoryNameSnapshot)).append(',')
            sb.append(tx.amount).append(',')
            sb.append(escapeCsv(tx.notes)).append(',')
            sb.append(escapeCsv(tx.method.labelId))
            sb.appendLine()
        }
        return sb.toString()
    }

    fun parseCsv(rawContent: String): CsvRawTable {
        val cleaned = rawContent.removePrefix("\uFEFF")
        val lines = cleaned.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return CsvRawTable(emptyList(), emptyList())

        val delimiter = detectDelimiter(lines.first())
        val parsed = lines.map { parseCsvLine(it, delimiter) }
        val headers = parsed.first().mapIndexed { idx, h ->
            h.trim().ifBlank { "Kolom ${idx + 1}" }
        }
        val rows = parsed.drop(1)
        return CsvRawTable(headers = headers, rows = rows)
    }

    fun guessMapping(headers: List<String>): CsvColumnMapping {
        fun findIndex(vararg keywords: String, fallback: Int): Int {
            val idx = headers.indexOfFirst { header ->
                val lower = header.lowercase()
                keywords.any { it in lower }
            }
            return if (idx >= 0) idx else fallback.coerceAtMost((headers.size - 1).coerceAtLeast(0))
        }
        val notesIdx = headers.indexOfFirst {
            val l = it.lowercase()
            "catatan" in l || "note" in l || "memo" in l
        }
        return CsvColumnMapping(
            dateColumn = findIndex("tanggal", "date", "tgl", fallback = 0),
            typeColumn = findIndex("jenis", "tipe", "type", fallback = 1),
            descriptionColumn = findIndex("deskripsi", "nama", "keterangan", "desc", fallback = 2),
            categoryColumn = findIndex("kategori", "category", fallback = 3),
            amountColumn = findIndex("nominal", "jumlah", "amount", "nilai", fallback = 4),
            notesColumn = notesIdx,
        )
    }

    fun validateAndPreview(
        table: CsvRawTable,
        mapping: CsvColumnMapping,
        categories: List<CategoryEntity>,
        categoryOverrides: Map<String, String>,
        existingActiveTransactions: List<TransactionEntity>,
    ): CsvImportPreview {
        val valid = mutableListOf<CsvValidatedRow>()
        val errors = mutableListOf<CsvValidatedRow>()
        val unmapped = linkedSetOf<String>()
        var dupCount = 0

        // Track both already-saved active transactions AND rows already accepted earlier in this CSV
        val seenTransactions = existingActiveTransactions
            .filter { it.deletedAt == null }
            .toMutableList()

        val now = System.currentTimeMillis()
        table.rows.forEachIndexed { idx, cols ->
            val rowNum = idx + 2
            val dateRaw = cols.getOrNull(mapping.dateColumn).orEmpty().trim()
            val typeRaw = cols.getOrNull(mapping.typeColumn).orEmpty().trim()
            val descRaw = cols.getOrNull(mapping.descriptionColumn).orEmpty().trim()
            val catRaw = cols.getOrNull(mapping.categoryColumn).orEmpty().trim()
            val amountRaw = cols.getOrNull(mapping.amountColumn).orEmpty().trim()
            val notesRaw = if (mapping.notesColumn >= 0) cols.getOrNull(mapping.notesColumn).orEmpty().trim() else ""

            val dateMillis = Formatters.parseIsoDateOrNull(dateRaw)
            val parsedType = parseTransactionType(typeRaw)
            val parsedAmount = parseCsvAmount(amountRaw)

            val rowErrors = mutableListOf<String>()
            if (dateMillis == null) rowErrors.add("Format tanggal tidak valid ('$dateRaw')")
            if (parsedType == null) rowErrors.add("Jenis transaksi tidak dikenali ('$typeRaw')")
            if (parsedAmount == null || parsedAmount <= 0L) rowErrors.add("Nominal harus angka positif ('$amountRaw')")

            if (rowErrors.isNotEmpty()) {
                errors.add(
                    CsvValidatedRow(
                        rowNumber = rowNum,
                        transaction = null,
                        errorMessage = rowErrors.joinToString("; "),
                        isPotentialDuplicate = false,
                        sourceCategory = catRaw,
                    ),
                )
            } else {
                val txType = parsedType!!
                val txAmount = parsedAmount!!
                val txDate = dateMillis!!

                val resolvedCatName = categoryOverrides[catRaw] ?: catRaw.ifBlank { "Lainnya" }
                val matchedCat = categories.firstOrNull {
                    it.transactionType == txType && it.name.equals(resolvedCatName, ignoreCase = true)
                }
                if (matchedCat == null && catRaw.isNotBlank() && !categoryOverrides.containsKey(catRaw)) {
                    unmapped.add(catRaw)
                }
                val finalCat = matchedCat ?: categories.firstOrNull {
                    it.transactionType == txType && it.name.equals("Lainnya", ignoreCase = true)
                }
                val finalCatName = matchedCat?.name ?: resolvedCatName.ifBlank { "Lainnya" }
                val finalDesc = descRaw.ifBlank { finalCatName }

                val entity = TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = txType.name,
                    amount = txAmount,
                    categoryId = finalCat?.id,
                    categoryNameSnapshot = finalCatName,
                    dateMillis = txDate,
                    periodKey = Formatters.periodKeyFromMillis(txDate),
                    description = finalDesc,
                    notes = notesRaw,
                    inputMethod = InputMethod.CSV.name,
                    createdAt = now + idx,
                    updatedAt = now + idx,
                )

                val isDup = seenTransactions.any { existing -> isDuplicateTransaction(entity, existing) }
                if (isDup) {
                    dupCount++
                } else {
                    seenTransactions.add(entity)
                }

                valid.add(
                    CsvValidatedRow(
                        rowNumber = rowNum,
                        transaction = entity,
                        errorMessage = null,
                        isPotentialDuplicate = isDup,
                        sourceCategory = catRaw,
                    ),
                )
            }
        }

        return CsvImportPreview(
            validRows = valid,
            errorRows = errors,
            duplicateCount = dupCount,
            unmappedCategories = unmapped.toList(),
        )
    }

    /**
     * Exact CSV-import duplicate check. Applies ONLY to CSV batch import (never blocks manual entry).
     * Matches on active status, same calendar day (yyyy-MM-dd), same transaction type, same amount,
     * and same normalized description.
     */
    fun isDuplicateTransaction(candidate: TransactionEntity, existing: TransactionEntity): Boolean {
        if (existing.deletedAt != null) return false
        if (candidate.type != existing.type) return false
        if (candidate.amount != existing.amount) return false
        if (Formatters.formatIsoDate(candidate.dateMillis) != Formatters.formatIsoDate(existing.dateMillis)) {
            return false
        }
        val candDesc = normalizeKeyText(candidate.description)
        val existDesc = normalizeKeyText(existing.description)
        return candDesc == existDesc
    }

    /**
     * Filters out transactions that already exist in [existingActive] OR appear multiple times inside [incoming].
     */
    fun filterOutDuplicates(
        incoming: List<TransactionEntity>,
        existingActive: List<TransactionEntity>,
    ): CsvDeduplicationResult {
        val seen = existingActive.filter { it.deletedAt == null }.toMutableList()
        val unique = mutableListOf<TransactionEntity>()
        var skipped = 0
        for (candidate in incoming) {
            if (seen.any { existing -> isDuplicateTransaction(candidate, existing) }) {
                skipped++
            } else {
                seen.add(candidate)
                unique.add(candidate)
            }
        }
        return CsvDeduplicationResult(
            uniqueTransactions = unique,
            skippedDuplicateCount = skipped,
        )
    }

    private fun normalizeKeyText(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    internal fun parseCsvAmount(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("-") || (trimmed.startsWith("(") && trimmed.endsWith(")"))) {
            return null
        }
        // Strip currency prefix/spaces
        val stripped = trimmed.replace(Regex("(?i)rp\\.?|\\s"), "")
        // Handle trailing decimal suffix like 50000.00 or 50.000,00 without breaking thousand separators (50.000)
        val withoutDecimals = when {
            Regex(".*,\\d{1,2}$").matches(stripped) && stripped.count { it == ',' } == 1 ->
                stripped.substringBeforeLast(',')
            Regex(".*\\.\\d{1,2}$").matches(stripped) && stripped.count { it == '.' } == 1 ->
                stripped.substringBeforeLast('.')
            else -> stripped
        }
        val digits = withoutDecimals.replace(Regex("[^0-9]"), "")
        return digits.toLongOrNull()
    }

    private fun parseTransactionType(raw: String): TransactionType? {
        val lower = raw.trim().lowercase()
        return when {
            lower in listOf("pemasukan", "income", "masuk", "kredit", "credit", "+") -> TransactionType.INCOME
            lower in listOf("pengeluaran", "expense", "keluar", "debit", "-") -> TransactionType.EXPENSE
            else -> null
        }
    }

    private fun detectDelimiter(headerLine: String): Char {
        val commas = headerLine.count { it == ',' }
        val semicolons = headerLine.count { it == ';' }
        return if (semicolons > commas) ';' else ','
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
