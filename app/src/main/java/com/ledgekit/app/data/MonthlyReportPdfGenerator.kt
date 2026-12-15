package com.ledgekit.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

data class CategoryReportRow(
    val name: String,
    val amountPaise: Long,
    val percent: Double
)

data class MonthlyReportData(
    val monthLabel: String,
    val currencySymbol: String,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val netSavingsPaise: Long,
    val savingsRatePercent: Double,
    val transactionCount: Int,
    val categoryBreakdown: List<CategoryReportRow>,
    val topExpenses: List<TransactionEntity>,
    val businessPnl: MonthlyBusinessPnL?
)

/**
 * On-device A4 PDF generator for monthly personal & business financial statements.
 * Uses Android's built-in [PdfDocument] (API 26+) with zero external dependencies
 * and exact integer-paise arithmetic.
 */
object MonthlyReportPdfGenerator {

    fun buildMonthlyReportData(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        yearMonth: YearMonth = YearMonth.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyReportData {
        val currency = LedgerQueries.primaryCurrencySymbol(wallets)
        val monthRange = LedgerQueries.calendarMonth(yearMonth, zoneId)
        val catMap = categories.associateBy { it.id }

        val scopedTxs = LedgerQueries.scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = null,
            includeIncomingTransfers = false
        )
        val monthTxs = scopedTxs.filter {
            LedgerQueries.isCounted(it, nowMillis, zoneId) && it.dateMillis in monthRange
        }
        val expenses = monthTxs.filter { it.type == TxType.EXPENSE }

        val totalInc = LedgerQueries.incomePaise(scopedTxs, monthRange, nowMillis, zoneId)
        val totalExp = LedgerQueries.expensePaise(scopedTxs, monthRange, nowMillis, zoneId)
        val netSavings = totalInc - totalExp
        val savingsRate = if (totalInc > 0L) (netSavings * 100.0) / totalInc else 0.0

        val expDenom = totalExp.coerceAtLeast(1L)
        val catRows = LedgerQueries.expenseByCategoryPaise(
            transactions = scopedTxs,
            categories = categories,
            range = monthRange,
            nowMillis = nowMillis,
            zoneId = zoneId
        ).entries
            .map { (parentId, sum) ->
                CategoryReportRow(
                    name = catMap[parentId]?.name ?: "Uncategorized",
                    amountPaise = sum,
                    percent = (sum * 100.0) / expDenom
                )
            }
            .sortedByDescending { it.amountPaise }
            .take(8)

        val topExpenses = expenses.sortedByDescending { it.effectiveAmountPaise }.take(12)

        val monthName = yearMonth.month.getDisplayName(TextStyle.FULL, Locale.US)
        val monthLabel = "$monthName ${yearMonth.year}"

        // Clamp to end of requested month or `nowMillis` so past months include full days 1..31
        // while the current month still excludes future-dated rows.
        val bizAnchorMillis = minOf(nowMillis, monthRange.endExclusive - 1L)
        val bizPnl = BusinessFinanceEngine.computeMonthlyPnL(wallets, categories, transactions, bizAnchorMillis, zoneId)
            .takeIf { it.revenuePaise > 0L || it.cogsPaise > 0L || it.operatingExpensePaise > 0L }

        return MonthlyReportData(
            monthLabel = monthLabel,
            currencySymbol = currency,
            totalIncomePaise = totalInc,
            totalExpensePaise = totalExp,
            netSavingsPaise = netSavings,
            savingsRatePercent = savingsRate,
            transactionCount = monthTxs.size,
            categoryBreakdown = catRows,
            topExpenses = topExpenses,
            businessPnl = bizPnl
        )
    }

    fun generatePdfFile(
        context: Context,
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        yearMonth: YearMonth = YearMonth.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): File {
        val data = buildMonthlyReportData(wallets, categories, transactions, yearMonth, zoneId, nowMillis)
        val catMap = categories.associateBy { it.id }

        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val doc = PdfDocument()
        try {
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val bgPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

        // Header banner
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E1B4B") }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 94f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7D2FE")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("LedgeKit Monthly Financial Statement", margin, 42f, titlePaint)
        canvas.drawText(
            "${data.monthLabel}  •  ${data.transactionCount} paid transactions  •  Generated ${DateTimeFormatters.formatDayMonthYear(System.currentTimeMillis(), zoneId)}",
            margin,
            66f,
            subtitlePaint
        )

        var y = 116f

        // 3 KPI Summary Cards
        val cardGap = 12f
        val cardWidth = (contentWidth - cardGap * 2) / 3f
        val cardHeight = 64f
        drawKpiCard(
            canvas, margin, y, cardWidth, cardHeight,
            label = "TOTAL INCOME",
            value = formatMoney(data.totalIncomePaise, data.currencySymbol),
            accentHex = "#059669"
        )
        drawKpiCard(
            canvas, margin + cardWidth + cardGap, y, cardWidth, cardHeight,
            label = "TOTAL EXPENSE",
            value = formatMoney(data.totalExpensePaise, data.currencySymbol),
            accentHex = "#DC2626"
        )
        val rateSuffix = if (data.totalIncomePaise > 0L) {
            " (${String.format(Locale.US, "%.0f%%", data.savingsRatePercent)})"
        } else ""
        drawKpiCard(
            canvas, margin + (cardWidth + cardGap) * 2, y, cardWidth, cardHeight,
            label = "NET SAVINGS$rateSuffix",
            value = formatMoney(data.netSavingsPaise, data.currencySymbol),
            accentHex = if (data.netSavingsPaise >= 0L) "#4F46E5" else "#B91C1C"
        )

        y += cardHeight + 24f

        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E5E7EB")
            strokeWidth = 0.8f
        }

        // Business P&L Snapshot (if present)
        data.businessPnl?.let { pnl ->
            canvas.drawText("Business P&L Snapshot (${pnl.monthLabel})", margin, y, sectionPaint)
            y += 10f
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EEF2FF") }
            val rect = RectF(margin, y, margin + contentWidth, y + 42f)
            canvas.drawRoundRect(rect, 8f, 8f, boxPaint)
            canvas.drawText(
                "Revenue: ${formatMoney(pnl.revenuePaise, pnl.currencySymbol)}   •   COGS: ${formatMoney(pnl.cogsPaise, pnl.currencySymbol)}   •   OpEx: ${formatMoney(pnl.operatingExpensePaise, pnl.currencySymbol)}",
                margin + 12f,
                y + 17f,
                bodyPaint
            )
            canvas.drawText(
                "Gross Profit: ${formatMoney(pnl.grossProfitPaise, pnl.currencySymbol)}   •   Net Profit: ${formatMoney(pnl.netProfitPaise, pnl.currencySymbol)} (${String.format(Locale.US, "%.1f%%", pnl.marginPercent)} margin)",
                margin + 12f,
                y + 33f,
                boldBodyPaint
            )
            y += 60f
        }

        // Category Breakdown
        canvas.drawText("Spending by Category", margin, y, sectionPaint)
        y += 16f
        if (data.categoryBreakdown.isEmpty()) {
            canvas.drawText("No paid expenses recorded for ${data.monthLabel}.", margin, y, mutedPaint)
            y += 20f
        } else {
            val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3F4F6") }
            val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4F46E5") }
            val maxBarW = 190f
            val barX = margin + 175f
            for (row in data.categoryBreakdown) {
                if (y > 500f) break
                val label = row.name.take(26)
                canvas.drawText(label, margin, y, bodyPaint)
                canvas.drawRoundRect(RectF(barX, y - 8f, barX + maxBarW, y + 1f), 4f, 4f, barBgPaint)
                val fillW = ((row.percent / 100.0).toFloat().coerceIn(0.02f, 1f)) * maxBarW
                canvas.drawRoundRect(RectF(barX, y - 8f, barX + fillW, y + 1f), 4f, 4f, barFillPaint)
                val amtStr = "${formatMoney(row.amountPaise, data.currencySymbol)} (${String.format(Locale.US, "%.0f%%", row.percent)})"
                val wAmt = boldBodyPaint.measureText(amtStr)
                canvas.drawText(amtStr, pageWidth - margin - wAmt, y, boldBodyPaint)
                y += 18f
            }
            y += 10f
        }

        // Top Expenses Table
        canvas.drawText("Top Expenses (${data.monthLabel})", margin, y, sectionPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 14f

        canvas.drawText("Date", margin, y, mutedPaint)
        canvas.drawText("Description", margin + 72f, y, mutedPaint)
        canvas.drawText("Category", margin + 305f, y, mutedPaint)
        val amtHdr = "Amount"
        canvas.drawText(amtHdr, pageWidth - margin - mutedPaint.measureText(amtHdr), y, mutedPaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 14f

        if (data.topExpenses.isEmpty()) {
            canvas.drawText("No expenses to list.", margin, y, mutedPaint)
        } else {
            for (tx in data.topExpenses) {
                if (y > pageHeight - 52f) break
                val dateStr = DateTimeFormatters.formatDayMonth(tx.dateMillis, zoneId)
                val titleStr = tx.title.ifBlank { "Expense" }.take(34)
                val catStr = (catMap[tx.categoryId]?.name ?: "Uncategorized").take(20)
                val amtStr = formatMoney(tx.effectiveAmountPaise, data.currencySymbol)

                canvas.drawText(dateStr, margin, y, mutedPaint)
                canvas.drawText(titleStr, margin + 72f, y, bodyPaint)
                canvas.drawText(catStr, margin + 305f, y, mutedPaint)
                canvas.drawText(amtStr, pageWidth - margin - boldBodyPaint.measureText(amtStr), y, boldBodyPaint)
                y += 17f
            }
        }

        // Footer
        val footerY = pageHeight - 24f
        canvas.drawLine(margin, footerY - 12f, pageWidth - margin, footerY - 12f, linePaint)
        canvas.drawText("Generated locally on-device by LedgeKit  •  100% Private", margin, footerY, mutedPaint)

        doc.finishPage(page)

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val fileName = "ledgekit-report-${yearMonth.year}-${String.format(Locale.US, "%02d", yearMonth.monthValue)}.pdf"
        val outFile = File(reportsDir, fileName)
        FileOutputStream(outFile).use { fos ->
            doc.writeTo(fos)
        }
        return outFile
        } finally {
            doc.close()
        }
    }

    fun sharePdfFile(context: Context, pdfFile: File, monthLabel: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "LedgeKit Monthly Report — $monthLabel")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Monthly PDF Report"))
    }

    private fun drawKpiCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        value: String,
        accentHex: String
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F9FAFB") }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 10f, 10f, bg)
        canvas.drawRoundRect(rect, 10f, 10f, border)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(accentHex)
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(label, x + 12f, y + 22f, labelPaint)
        canvas.drawText(value, x + 12f, y + 46f, valuePaint)
    }

    internal fun formatMoney(paise: Long, currencySymbol: String): String {
        val sign = if (paise < 0L) "-" else ""
        val absVal = abs(paise) / 100.0
        return if (abs(paise) % 100L == 0L) {
            String.format(Locale.US, "%s%s%,.0f", sign, currencySymbol, absVal)
        } else {
            String.format(Locale.US, "%s%s%,.2f", sign, currencySymbol, absVal)
        }
    }
}
