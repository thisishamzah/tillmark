package com.tillmark.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.tillmark.app.data.Settings
import com.tillmark.app.export.PdfReport
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.EntryFilter
import com.tillmark.core.Grouping
import com.tillmark.core.Ledger
import com.tillmark.core.TextMessage
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Robolectric has no PDF writer, so this draws the same pages onto pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PdfPageTest {
    @Test
    fun everyLineLandsOnExactlyOnePage() {
        val start = LocalDate.of(2026, 1, 1)
        val entries = (1L..90L).map {
            Entry(it, 1, it % 3 != 0L, 123_456_78 * it, start.plusDays(it), 600, "Fresh Farms", "Weekly delivery of stock", "Supplies", "Bank transfer")
        }
        val lines = Ledger.lines(entries, EntryFilter(), start).asReversed()
        val report = PdfReport("Corner shop", "All time", lines, Settings("$", Grouping.THOUSANDS))
        var next = 0
        var page = 0
        while (next < lines.size) {
            val picture = Bitmap.createBitmap(PdfReport.WIDTH * 2, PdfReport.HEIGHT * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture).apply { drawColor(Color.WHITE); scale(2f, 2f) }
            val after = report.drawPage(canvas, ++page, next)
            assertTrue(after > next)
            next = after
            val file = File("build/screenshots/pdf-$page.png").apply { parentFile?.mkdirs() }
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertEquals(3, page)
    }

    @Test
    fun statementEndsWithTheWholeDebtEvenWhenFiltered() {
        val today = LocalDate.of(2026, 12, 27)
        val entries = listOf(
            Entry(1, 1, false, 45_000, today.minusDays(40), 600, remark = "Bulk order"),
            Entry(2, 1, true, 50_000, today.minusDays(5), 600, remark = "Bank transfer"),
            Entry(3, 1, false, 27_500, today.minusDays(1), 600, remark = "Cakes and bread"),
        )
        val lines = Ledger.lines(entries, EntryFilter(), today)
        val settings = Settings("$", Grouping.THOUSANDS)
        val report = PdfReport("Maya Catering", "All time", lines.asReversed(), settings, BookKind.PERSON, lines.first().balanceMinor)
        val picture = Bitmap.createBitmap(PdfReport.WIDTH * 2, PdfReport.HEIGHT, Bitmap.Config.ARGB_8888)
        report.drawPage(Canvas(picture).apply { drawColor(Color.WHITE); scale(2f, 2f) }, 1, 0)
        File("build/screenshots/statement.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val payments = lines.filter { it.entry.isIn }
        val message = TextMessage.write("Maya Catering", "Received", payments, BookKind.PERSON, lines.first().balanceMinor, settings::format)
        assertTrue(message, message.contains("Maya Catering owes: $225.00"))
    }
}
