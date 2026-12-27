package com.tillmark.app

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.tillmark.app.data.Settings
import com.tillmark.app.export.Report
import com.tillmark.app.export.ReportKind
import com.tillmark.app.export.Reports
import com.tillmark.core.EntryFilter
import com.tillmark.core.Grouping
import com.tillmark.core.Ledger
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real screens and database, from adding a book to restoring a backup. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The default small screen: at larger sizes a dialog with a text field never reports idle under Robolectric.
@Config(sdk = [35])
abstract class AppFlow {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    protected val app get() = screen.activity.application as TillmarkApp

    @Before
    fun setUp() = app.settings.update(Settings("$", Grouping.THOUSANDS))

    protected fun waitFor(text: String) = screen.waitUntil("$text is shown", 10_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    protected fun type(label: String, value: String) {
        screen.onNode(hasSetTextAction() and hasText(label)).performTextInput(value)
    }

    protected fun tap(text: String) {
        screen.onNode(hasText(text) and hasClickAction()).performClick()
    }

    protected fun tapIcon(label: String) {
        screen.onNodeWithContentDescription(label).performClick()
    }

    protected fun addBook(name: String) {
        tapIcon("New book")
        type("Name", name)
        tap("Add")
        waitFor("Nothing recorded yet")
    }

    private fun waitForKeypad() = screen.waitUntil("the keypad is open", 10_000) {
        screen.onAllNodes(hasContentDescription("Equals")).fetchSemanticsNodes().isNotEmpty()
    }

    protected fun addEntry(button: String, amount: String, party: String, category: String) {
        tap(button)
        waitFor("New entry")
        waitForKeypad()
        val names = mapOf('+' to "Plus", '.' to "Point")
        for (key in amount) names[key]?.let(::tapIcon) ?: tap(key.toString())
        tap("Done")
        listOf("Customer or supplier" to party, "Category" to category).forEach { (label, value) ->
            screen.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextInput(value)
        }
        tap("Save")
        screen.waitUntil(10_000) { screen.onAllNodesWithText("New entry").fetchSemanticsNodes().isEmpty() }
        waitFor(party)
    }

    protected fun entriesOf(name: String) = runBlocking {
        val book = app.repository.books.first().first { it.name == name }
        app.repository.entries(book.id).first()
    }
}

class EntryFlowTest : AppFlow() {
    @Test
    fun recordEditDeleteAndUndo() {
        waitFor("Start your first book")
        addBook("Corner shop")
        addEntry("Cash in", "1200+50.50", "Walk-in sales", "Sales")
        addEntry("Cash out", "300", "Fresh Farms", "Supplies")
        waitFor("$950.50")

        tap("Summary")
        waitFor("Where money went")
        tap("Entries")

        waitFor("Fresh Farms")
        tap("Fresh Farms")
        waitFor("Edit entry")
        tapIcon("More")
        tap("Delete entry")
        tap("Delete")
        waitFor("Undo")
        assertEquals(1, entriesOf("Corner shop").size)
        tap("Undo")
        waitFor("Fresh Farms")
        assertEquals(2, entriesOf("Corner shop").size)

        tapIcon("Back")
        waitFor("Across your business books")
        assertEquals(2, screen.onAllNodesWithText("$950.50").fetchSemanticsNodes().size)
    }
}

class AmountCheckTest : AppFlow() {
    @Test
    fun rejectsAnEmptyAmount() {
        waitFor("Start your first book")
        addBook("Van")
        tap("Cash out")
        waitFor("New entry")
        tap("Save")
        screen.onNodeWithText("Enter an amount above zero, such as 250 or 120+35").assertIsDisplayed()
        assertEquals(0, entriesOf("Van").size)
    }
}

class BackupAndReportTest : AppFlow() {
    @Test
    fun backupAndReportsKeepEveryEntry() {
        waitFor("Start your first book")
        addBook("Job 14")
        addEntry("Cash in", "5000", "Client", "Advance")
        addEntry("Cash out", "1234.56", "Timber yard", "Materials")

        val zip = File(app.cacheDir, "backup.zip").apply { createNewFile() }
        runBlocking {
            app.backup.export(Uri.fromFile(zip))
            assertEquals(1, app.backup.import(Uri.fromFile(zip)))
        }
        val books = runBlocking { app.repository.books.first() }
        assertEquals(listOf(376544L, 376544L), books.map { it.balanceMinor })

        val lines = Ledger.lines(entriesOf("Job 14"), EntryFilter(), LocalDate.now())
        val report = Report("Job 14", "All time", lines)
        val whatsApp = "com.whatsapp"
        val file = runBlocking { Reports.share(app, ReportKind.EXCEL, report, app.settings.settings.value, whatsApp) }
        assertEquals(whatsApp, file.`package`)
        assertTrue(file.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(File(app.cacheDir, "shared/Job 14.xlsx").length() > 500)
        val text = runBlocking { Reports.share(app, ReportKind.TEXT, report, app.settings.settings.value, whatsApp) }
        assertTrue(text.getStringExtra(Intent.EXTRA_TEXT)!!.contains("Net: $3,765.44"))
        val csv = File(app.cacheDir, "saved.csv").apply { createNewFile() }
        runBlocking { Reports.save(app, Uri.fromFile(csv), ReportKind.CSV, report, app.settings.settings.value) }
        assertEquals(3, csv.readLines().size)

        assertEquals(emptyList<Any>(), Reports.installedWhatsApps(app))
        tapIcon("More")
        tap("Export or share")
        waitFor("Save to phone")
        assertTrue(screen.onAllNodesWithText("Send on WhatsApp").fetchSemanticsNodes().isEmpty())
    }
}
