package com.example.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.TransactionType
import com.example.domain.Formatters
import com.example.domain.PeriodSummary
import java.io.OutputStream
import java.util.UUID

/**
 * Generates a formal, bank-statement-style PDF mutation report per PRD Section 14.
 * Explicitly includes non-bank personal ledger disclaimer, report ID, generation timestamp
 * with timezone, balances, percentages, and Debit/Kredit/Saldo Berjalan table.
 */
object BankStylePdfGenerator {
    private const val PAGE_WIDTH = 595 // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val FOOTER_Y = 812f

    fun generate(
        outputStream: OutputStream,
        userName: String,
        summary: PeriodSummary,
        generatedAtMillis: Long = System.currentTimeMillis(),
        customPeriodLabel: String? = null,
    ): String {
        val cleanKey = summary.periodKey.filter { it.isLetterOrDigit() }.take(14).ifBlank { "CUSTOM" }
        val reportId = "CU-$cleanKey-${UUID.randomUUID().toString().take(6).uppercase()}"
        val generatedLabel = Formatters.formatDateTimeWithZone(generatedAtMillis)
        val periodLabel = customPeriodLabel?.takeIf { it.isNotBlank() } ?: Formatters.formatPeriodLabel(summary.periodKey)

        val document = PdfDocument()
        try {
        var pageNumber = 1

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(219, 234, 254)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 92, 168)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 24, 39)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val greenPaint = Paint(bodyBoldPaint).apply { color = Color.rgb(19, 138, 91) }
        val redPaint = Paint(bodyBoldPaint).apply { color = Color.rgb(201, 52, 59) }
        val headerBgPaint = Paint().apply { color = Color.rgb(13, 78, 150) }
        val cardBgPaint = Paint().apply { color = Color.rgb(245, 247, 251) }
        val tableHeaderBgPaint = Paint().apply { color = Color.rgb(226, 232, 240) }
        val linePaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.8f
        }

        fun drawFooter(canvas: Canvas, pageNum: Int) {
            canvas.drawLine(MARGIN, FOOTER_Y - 14f, PAGE_WIDTH - MARGIN, FOOTER_Y - 14f, linePaint)
            canvas.drawText(
                "Catatan: Laporan ini merupakan hasil pencatatan pribadi di Catat Uangku dan bukan dokumen/rekening koran resmi bank.",
                MARGIN,
                FOOTER_Y,
                mutedPaint,
            )
            val pageText = "Hal. $pageNum"
            canvas.drawText(pageText, PAGE_WIDTH - MARGIN - mutedPaint.measureText(pageText), FOOTER_Y, mutedPaint)
        }

        fun startPage(num: Int): Pair<PdfDocument.Page, Canvas> {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, num).create()
            val page = document.startPage(pageInfo)
            return page to page.canvas
        }

        var (page, canvas) = startPage(pageNumber)

        // Formal header banner
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 88f, headerBgPaint)
        canvas.drawText("CATAT UANGKU", MARGIN, 36f, titlePaint)
        canvas.drawText("Laporan Mutasi Keuangan Pribadi • Smart Money Management", MARGIN, 54f, subtitlePaint)
        canvas.drawText("ID Laporan: $reportId  |  Dibuat: $generatedLabel", MARGIN, 72f, subtitlePaint)

        var y = 110f

        // Metadata row
        canvas.drawText("Pemilik Catatan:", MARGIN, y, mutedPaint)
        canvas.drawText(userName, MARGIN + 85f, y, bodyBoldPaint)
        val periodMeta = "Periode Laporan: $periodLabel (${summary.periodKey})"
        canvas.drawText(periodMeta, PAGE_WIDTH - MARGIN - bodyBoldPaint.measureText(periodMeta), y, bodyBoldPaint)
        y += 18f

        // Summary box
        val boxTop = y
        val boxBottom = y + 72f
        canvas.drawRoundRect(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxBottom, 8f, 8f, cardBgPaint)

        val totalFlow = (summary.totalIncome + summary.totalExpense).coerceAtLeast(1L)
        val incPct = if (summary.totalIncome + summary.totalExpense > 0L) {
            (summary.totalIncome.toDouble() * 100.0) / totalFlow.toDouble()
        } else {
            0.0
        }
        val expPct = if (summary.totalIncome + summary.totalExpense > 0L) {
            (summary.totalExpense.toDouble() * 100.0) / totalFlow.toDouble()
        } else {
            0.0
        }

        val colW = (PAGE_WIDTH - MARGIN * 2) / 4f
        val labels = listOf("Saldo Awal", "Total Pemasukan", "Total Pengeluaran", "Saldo Akhir")
        val values = listOf(
            Formatters.formatRupiah(summary.openingBalance),
            Formatters.formatRupiah(summary.totalIncome),
            Formatters.formatRupiah(summary.totalExpense),
            Formatters.formatRupiah(summary.closingBalance),
        )
        val subNotes = listOf(
            summary.openingBalanceSource.labelId,
            "${Formatters.formatPercent(incPct)} dari arus kas",
            "${Formatters.formatPercent(expPct)} dari arus kas",
            "Awal + Masuk − Keluar",
        )
        labels.forEachIndexed { i, label ->
            val x = MARGIN + 10f + i * colW
            canvas.drawText(label, x, boxTop + 20f, mutedPaint)
            val valPaint = when (i) {
                1 -> greenPaint
                2 -> redPaint
                else -> bodyBoldPaint
            }
            canvas.drawText(values[i], x, boxTop + 39f, valPaint)
            canvas.drawText(subNotes[i], x, boxTop + 56f, mutedPaint)
        }
        y = boxBottom + 20f

        // Category breakdown (compact 2-column)
        canvas.drawText("RINGKASAN PERSENTASE KATEGORI", MARGIN, y, sectionPaint)
        y += 14f
        val leftX = MARGIN
        val rightX = PAGE_WIDTH / 2f + 10f
        canvas.drawText("Pemasukan", leftX, y, greenPaint)
        canvas.drawText("Pengeluaran", rightX, y, redPaint)
        y += 13f

        val maxCats = maxOf(summary.incomeBreakdown.size, summary.expenseBreakdown.size).coerceIn(1, 5)
        for (i in 0 until maxCats) {
            val inc = summary.incomeBreakdown.getOrNull(i)
            val exp = summary.expenseBreakdown.getOrNull(i)
            if (inc != null) {
                canvas.drawText(
                    "${inc.categoryName}: ${Formatters.formatRupiah(inc.totalAmount)} (${Formatters.formatPercent(inc.percentage)})",
                    leftX,
                    y,
                    bodyPaint,
                )
            } else if (i == 0) {
                canvas.drawText("Nihil", leftX, y, mutedPaint)
            }
            if (exp != null) {
                canvas.drawText(
                    "${exp.categoryName}: ${Formatters.formatRupiah(exp.totalAmount)} (${Formatters.formatPercent(exp.percentage)})",
                    rightX,
                    y,
                    bodyPaint,
                )
            } else if (i == 0) {
                canvas.drawText("Nihil", rightX, y, mutedPaint)
            }
            y += 13f
        }
        y += 12f

        // Table Header helper
        val xDate = MARGIN + 4f
        val xDesc = MARGIN + 72f
        val xDebit = MARGIN + 275f
        val xCredit = MARGIN + 365f
        val xBalance = MARGIN + 450f

        fun drawTableHeader(c: Canvas, topY: Float): Float {
            c.drawText("DAFTAR MUTASI TRANSAKSI (DEBIT = PENGELUARAN, KREDIT = PEMASUKAN)", MARGIN, topY, sectionPaint)
            val barTop = topY + 8f
            c.drawRect(MARGIN, barTop, PAGE_WIDTH - MARGIN, barTop + 20f, tableHeaderBgPaint)
            val textY = barTop + 13.5f
            c.drawText("Tanggal", xDate, textY, bodyBoldPaint)
            c.drawText("Deskripsi / Kategori", xDesc, textY, bodyBoldPaint)
            c.drawText("Debit", xDebit, textY, bodyBoldPaint)
            c.drawText("Kredit", xCredit, textY, bodyBoldPaint)
            c.drawText("Saldo Berjalan", xBalance, textY, bodyBoldPaint)
            return barTop + 32f
        }

        y = drawTableHeader(canvas, y)

        if (summary.runningItemsChronological.isEmpty()) {
            canvas.drawText(
                "Nihil — Tidak ada transaksi aktif pada periode $periodLabel.",
                xDate,
                y + 6f,
                mutedPaint,
            )
            y += 24f
        } else {
            for (item in summary.runningItemsChronological) {
                if (y > FOOTER_Y - 36f) {
                    drawFooter(canvas, pageNumber)
                    document.finishPage(page)
                    pageNumber++
                    val next = startPage(pageNumber)
                    page = next.first
                    canvas = next.second
                    y = drawTableHeader(canvas, 46f)
                }

                val tx = item.transaction
                val descTrim = if (tx.description.length > 28) tx.description.take(27) + "…" else tx.description
                canvas.drawText(Formatters.formatDate(tx.dateMillis), xDate, y, bodyPaint)
                canvas.drawText(descTrim, xDesc, y, bodyBoldPaint)
                canvas.drawText(tx.categoryNameSnapshot, xDesc, y + 11f, mutedPaint)

                if (tx.transactionType == TransactionType.EXPENSE) {
                    canvas.drawText(Formatters.formatRupiah(tx.amount), xDebit, y, redPaint)
                    canvas.drawText("-", xCredit, y, mutedPaint)
                } else {
                    canvas.drawText("-", xDebit, y, mutedPaint)
                    canvas.drawText(Formatters.formatRupiah(tx.amount), xCredit, y, greenPaint)
                }
                canvas.drawText(Formatters.formatRupiah(item.runningBalanceAfter), xBalance, y, bodyBoldPaint)
                canvas.drawLine(MARGIN, y + 17f, PAGE_WIDTH - MARGIN, y + 17f, linePaint)
                y += 26f
            }
        }

        drawFooter(canvas, pageNumber)
        document.finishPage(page)

        document.writeTo(outputStream)
        return reportId
        } finally {
            document.close()
        }
    }
}
