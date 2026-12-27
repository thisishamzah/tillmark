package com.tillmark.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import com.tillmark.app.data.Settings
import com.tillmark.core.Ledger
import com.tillmark.core.LedgerLine
import com.tillmark.core.Xlsx
import java.io.File
import java.io.OutputStream
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ReportKind(val extension: String, val mime: String) {
    PDF("pdf", "application/pdf"),
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
}

object Reports {
    /** Writes the report and returns the share sheet for it. [lines] arrive newest first. */
    suspend fun share(
        context: Context, kind: ReportKind, bookName: String, subtitle: String, lines: List<LedgerLine>, settings: Settings,
    ): Intent = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "shared").apply {
            deleteRecursively()
            mkdirs()
        }
        val safeName = bookName.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifEmpty { "Book" }
        val file = File(folder, "$safeName.${kind.extension}")
        val oldestFirst = lines.asReversed()
        file.outputStream().use { out ->
            when (kind) {
                ReportKind.PDF -> PdfReport(bookName, subtitle, oldestFirst, settings).write(out)
                ReportKind.EXCEL -> Xlsx.write(out, oldestFirst)
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(kind.mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        Intent.createChooser(send, "Share report")
    }
}

internal class PdfReport(
    private val title: String,
    private val subtitle: String,
    private val lines: List<LedgerLine>,
    private val settings: Settings,
) {
    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
    private val bold = TextPaint(body).apply { typeface = Typeface.DEFAULT_BOLD }
    private val heading = TextPaint(bold).apply { textSize = 18f }
    private val rule = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.6f }
    private val day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

    fun write(out: OutputStream) {
        val document = PdfDocument()
        try {
            var next = 0
            var pageNumber = 1
            do {
                val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, pageNumber).create())
                next = drawPage(page.canvas, pageNumber, next)
                document.finishPage(page)
                pageNumber++
            } while (next < lines.size)
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    /** Draws lines from [first] on until the page is full, and returns the index of the next one. */
    fun drawPage(canvas: Canvas, pageNumber: Int, first: Int): Int {
        var next = first
        var y = MARGIN + 12f
        if (pageNumber == 1) y = drawSummary(canvas, y)
        y = drawHeadings(canvas, y)
        while (next < lines.size && y < HEIGHT - MARGIN - ROW) {
            y = drawLine(canvas, lines[next++], y)
        }
        right(canvas, "Page $pageNumber", RIGHT, HEIGHT - MARGIN / 2, body)
        return next
    }

    private fun drawSummary(canvas: Canvas, top: Float): Float {
        val totals = Ledger.totals(lines.map { it.entry })
        left(canvas, title, MARGIN, RIGHT - MARGIN, top + 6, heading)
        left(canvas, subtitle, MARGIN, RIGHT - MARGIN, top + 24, body)
        val y = top + 50
        listOf("Cash in" to totals.inMinor, "Cash out" to totals.outMinor, "Net" to totals.netMinor)
            .forEachIndexed { index, (label, amount) ->
                val x = MARGIN + index * 172f
                left(canvas, label, x, 160f, y, body)
                left(canvas, settings.format(amount), x, 160f, y + 14, bold)
            }
        return y + 44
    }

    private fun drawHeadings(canvas: Canvas, y: Float): Float {
        left(canvas, "Date", MARGIN, 64f, y, bold)
        left(canvas, "Details", DETAILS, 160f, y, bold)
        right(canvas, "Cash in", IN, y, bold)
        right(canvas, "Cash out", OUT, y, bold)
        right(canvas, "Balance", RIGHT, y, bold)
        canvas.drawLine(MARGIN, y + 6, RIGHT, y + 6, rule)
        return y + ROW
    }

    private fun drawLine(canvas: Canvas, line: LedgerLine, y: Float): Float {
        val entry = line.entry
        val details = listOf(entry.party, entry.remark, entry.category, entry.mode)
            .filter { it.isNotBlank() }.joinToString(", ").replace('\n', ' ')
        left(canvas, entry.date.format(day), MARGIN, 66f, y, body)
        left(canvas, details, DETAILS, 172f, y, body)
        right(canvas, settings.format(entry.amountMinor), if (entry.isIn) IN else OUT, y, body)
        right(canvas, settings.format(line.balanceMinor), RIGHT, y, body)
        canvas.drawLine(MARGIN, y + 6, RIGHT, y + 6, rule)
        return y + ROW
    }

    private fun left(canvas: Canvas, text: String, x: Float, width: Float, y: Float, paint: TextPaint) {
        val fitted = TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END)
        canvas.drawText(fitted, 0, fitted.length, x, y, paint)
    }

    private fun right(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) =
        canvas.drawText(text, x - paint.measureText(text), y, paint)

    companion object {
        const val WIDTH = 595
        const val HEIGHT = 842
        private const val MARGIN = 36f
        private const val RIGHT = WIDTH - MARGIN
        private const val DETAILS = 106f
        private const val IN = 372f
        private const val OUT = 466f
        private const val ROW = 19f
    }
}
