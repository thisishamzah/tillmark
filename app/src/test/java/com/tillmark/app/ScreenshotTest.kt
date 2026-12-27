package com.tillmark.app

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.tillmark.app.data.Settings
import com.tillmark.app.data.TextReader
import com.tillmark.core.Attachment
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.Grouping
import com.tillmark.core.TextRun
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class LightScreenshotTest : WalkThrough("light")

@Config(sdk = [35], qualifiers = "w400dp-h860dp-night-xhdpi")
class DarkScreenshotTest : WalkThrough("dark")

/** Uses a stand-in for the text reader, whose native code only runs on a phone. */
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ReceiptReadingTest : Screenshots("light") {
    @Test
    fun receiptsAreAddedUpAndConfirmed() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        var read = 0
        app.textReader = TextReader {
            val total = listOf("42.50", "8.25")[read++]
            listOf("GREEN LANE MARKET", "Date 2026-11-14", "TOTAL $total").mapIndexed { i, text -> TextRun(text, 0, i * 40, 200, i * 40 + 20) }
        }
        val entry = runBlocking {
            val book = app.repository.addBook("Corner shop")
            val photos = (1..2).map { number ->
                Attachment(app.files.newName("jpg"), "Photo $number").also { photo ->
                    val picture = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(236, 226, 205)) }
                    app.files.file(photo.file).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                }
            }
            app.repository.save(Entry(0, book, false, 100, LocalDate.now(), 600, remark = "Stock", attachments = photos))
            app.repository.entries(book).first().single()
        }
        waitFor("Corner shop")
        screen.onNodeWithText("Corner shop").performClick()
        waitFor("Stock")
        screen.onNodeWithText("Stock").performClick()
        waitFor("Read receipt")
        repeat(2) { screen.onAllNodesWithText("Read receipt")[0].performScrollTo().performClick(); screen.waitForIdle() }
        waitFor("Read from 2 receipts")
        screen.onNodeWithText("Fill in").performScrollTo()
        capture("receipts")
        screen.onNodeWithText("Fill in").performClick()
        waitFor("= $50.75")
        screen.onNodeWithText("Save").performClick()
        waitFor("GREEN LANE MARKET")
        val saved = runBlocking { app.repository.entry(entry.id)!! }
        assertEquals(5_075L, saved.amountMinor)
        assertEquals(entry.date, saved.date)
        assertEquals(entry.attachments, saved.attachments)
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
class LightOverviewTest : OverviewPicture("light")

@Config(sdk = [35], qualifiers = "w400dp-h1900dp-night-xhdpi")
class DarkOverviewTest : OverviewPicture("dark")

abstract class OverviewPicture(folder: String) : Screenshots(folder) {
    @Test
    fun overview() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        runBlocking {
            val books = listOf("Corner shop", "Delivery van").map { app.repository.addBook(it) }
            val today = LocalDate.now()
            for (back in 0L..5L) {
                val day = today.minusMonths(back).withDayOfMonth(1)
                listOf(
                    Entry(0, books[0], true, 412_000 - back * 23_000, day, 1080, "", "Till", "Sales", "Cash"),
                    Entry(0, books[0], false, 121_000 - back * 6_000, day, 600, "Fresh Farms", "", "Supplies", "Card"),
                    Entry(0, books[0], false, 90_000, day, 610, "Sam", "", "Wages", "Bank transfer"),
                    Entry(0, books[1], false, 31_500 + back * 2_500, day, 620, "City Fuel", "", "Transport", "Card"),
                ).forEach { app.repository.save(it) }
            }
        }
        waitFor("See totals and trends")
        screen.onNodeWithText("See totals and trends").performClick()
        waitFor("Where money went")
        capture("overview")
        waitFor("Money moved by book")
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h1000dp-xhdpi")
class LightLedgerTest : LedgerPictures("light")

@Config(sdk = [35], qualifiers = "w400dp-h1000dp-night-xhdpi")
class DarkLedgerTest : LedgerPictures("dark")

abstract class LedgerPictures(folder: String) : Screenshots(folder) {
    @Test
    fun ledger() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        val today = LocalDate.now()
        fun entry(book: Long, isIn: Boolean, minor: Long, daysAgo: Long, note: String, due: LocalDate? = null) =
            Entry(0, book, isIn, minor, today.minusDays(daysAgo), 600, remark = note, due = due)
        runBlocking {
            val (maya, farm, tom, lena) = listOf("Maya Catering", "Fresh Farms", "Tom Baker", "Lena Ortiz")
                .map { app.repository.addBook(it, BookKind.PERSON) }
            listOf(
                entry(maya, false, 45_000, 40, "Bulk order", today.minusDays(10)), entry(maya, false, 18_000, 12, "Cakes", today.minusDays(3)),
                entry(maya, true, 50_000, 5, "Bank transfer"), entry(maya, false, 9_500, 1, "Bread", today.plusDays(20)),
                entry(farm, true, 32_000, 6, "Vegetables on account", today.plusDays(8)),
                entry(tom, false, 6_000, 9, "Loan"), entry(tom, true, 6_000, 2, "Paid back"),
                entry(lena, false, 12_500, 3, "Birthday order"),
            ).forEach { app.repository.save(it) }
        }
        screen.onNodeWithText("Ledger").performClick()
        waitFor("Lena Ortiz")
        waitFor("Overdue 1")
        capture("ledger")
        screen.onNodeWithText("Maya Catering").performClick()
        waitFor("Settle up")
        waitFor("Paid")
        capture("person")
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h1500dp-xhdpi")
class LightSpendingTest : SpendingPicture("light")

@Config(sdk = [35], qualifiers = "w400dp-h1500dp-night-xhdpi")
class DarkSpendingTest : SpendingPicture("dark")

abstract class SpendingPicture(folder: String) : Screenshots(folder) {
    @Test
    fun spending() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        val today = LocalDate.now()
        runBlocking {
            val book = app.repository.addBook("My spending", BookKind.PERSONAL)
            for (back in 0L..4L) {
                val day = today.minusMonths(back).withDayOfMonth(1)
                listOf(
                    Entry(0, book, false, 90_000, day, 540, "", "Flat", "Rent"),
                    Entry(0, book, false, 31_240 + back * 4_000, day, 600, "Green Lane Market", "", "Groceries", "Card"),
                    Entry(0, book, false, 16_800 - back * 2_000, day, 1200, "", "Dinner with friends", "Eating out", "Card"),
                    Entry(0, book, false, 4_200, day, 500, "", "Bus pass", "Transport"),
                ).forEach { app.repository.save(it) }
            }
            app.repository.setLimit(book, "", 180_000)
            app.repository.setLimit(book, "Groceries", 40_000)
            app.repository.setLimit(book, "Eating out", 15_000)
        }
        screen.onNodeWithText("My spending").performClick()
        waitFor("$18.00 over the limit of $150.00")
        capture("spending")
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ExportDialogTest : Screenshots("light") {
    /** Pretends WhatsApp is installed. The dialog is its own window, so it is pictured by itself. */
    @Test
    fun exportDialog() {
        val app = screen.activity.application as TillmarkApp
        val launcher = ComponentName("com.whatsapp", "com.whatsapp.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        runBlocking {
            val shop = app.repository.addBook("Corner shop")
            app.repository.save(Entry(0, shop, true, 84_250, LocalDate.now(), 1090, "", "Till at closing"))
        }
        waitFor("Corner shop")
        screen.onNodeWithText("Corner shop").performClick()
        waitFor("Till at closing")
        screen.onNodeWithContentDescription("More").performClick()
        screen.onNodeWithText("Export or share").performClick()
        waitFor("Send on WhatsApp")
        capture("export", screen.onNode(isDialog()))
        screen.onNodeWithText("Text message").performClick()
        screen.onNodeWithText("Send on WhatsApp").performClick()
        screen.waitUntil(10_000) { screen.onAllNodesWithText("Send on WhatsApp").fetchSemanticsNodes().isEmpty() }
        val sent = shadowOf(app).nextStartedActivity
        assertEquals("com.whatsapp", sent.`package`)
        assertEquals(Intent.ACTION_SEND, sent.action)
    }
}

abstract class WalkThrough(folder: String) : Screenshots(folder) {
    @Test
    fun walkThrough() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        runBlocking {
            val shop = app.repository.addBook("Corner shop")
            val person = app.repository.addBook("Maya Catering", BookKind.PERSON)
            val today = LocalDate.now()
            listOf(
                Entry(0, shop, true, 84_250, today, 1090, "", "Till at closing", "Sales", "Cash"),
                Entry(0, shop, false, 21_375, today, 610, "Fresh Farms", "Vegetables and fruit", "Supplies", "Card"),
                Entry(0, shop, true, 79_900, today.minusDays(1), 1085, "", "Till at closing", "Sales", "Cash"),
                Entry(0, shop, false, 36_000, today.minusDays(1), 720, "Sam", "Weekly wages", "Wages", "Bank transfer"),
                Entry(0, shop, false, 4_510, today.minusDays(1), 560, "", "Van fuel", "Transport", "Card"),
                Entry(0, person, false, 45_000, today, 700, "Maya", "Bulk order, pay later", "Sales", ""),
            ).forEach { app.repository.save(it) }
        }
        waitFor("Corner shop")
        capture("books")
        screen.onNodeWithText("Corner shop").performClick()
        waitFor("Fresh Farms")
        capture("book")
        screen.onNodeWithText("Summary").performClick()
        waitFor("Where money went")
        capture("summary")
        screen.onNodeWithText("Entries").performClick()
        waitFor("Fresh Farms")
        screen.onNodeWithText("Fresh Farms").performClick()
        waitFor("213.75")
        capture("entry")
        screen.onNodeWithText("213.75").performClick()
        screen.onNodeWithContentDescription("Plus").performClick()
        listOf("5", "0").forEach { screen.onNodeWithText(it).performClick() }
        waitFor("= $263.75")
        capture("calculator")
        screen.onNodeWithContentDescription("Close").performClick()
        waitFor("Discard this entry?")
        screen.onNodeWithText("Discard").performClick()
        waitFor("Balance")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Across your business books")
        screen.onNodeWithContentDescription("Settings").performClick()
        waitFor("Save a backup")
        capture("settings")
        screen.onNodeWithText("Choose a currency").performClick()
        waitFor("Pakistani Rupee")
        capture("currency")
        screen.onNodeWithText("Pakistani Rupee").performClick()
        waitFor("Currency: PKR (Rs)")
        assertEquals("Rs\u00A01,250.00", app.settings.settings.value.format(125_000))
    }
}

/** Saves pictures of the screens in app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Screenshots(private val folder: String) {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    protected fun waitFor(text: String) = screen.waitUntil(10_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    protected fun capture(name: String, node: SemanticsNodeInteraction = screen.onRoot()) {
        val file = File("build/screenshots/$folder-$name.png").apply { parentFile?.mkdirs() }
        val picture = node.captureToImage().asAndroidBitmap()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
