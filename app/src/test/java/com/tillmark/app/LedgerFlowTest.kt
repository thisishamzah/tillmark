package com.tillmark.app

import android.content.Intent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private fun booksOf(app: TillmarkApp) = runBlocking { app.repository.books.first() }

class OwedAtZeroTest : AppFlow() {
    @Test
    fun whatIsOwedShowsOnEveryTabEvenAtZero() {
        waitFor("Start your first book")
        for (tab in listOf("Books", "Ledger", "My spending")) {
            tap(tab)
            waitFor("Owed to you")
            waitFor("You owe")
        }
    }
}

class SettleTest : AppFlow() {
    @Test
    fun settlingClearsTheDebtAndCanFillTheCashBook() {
        runBlocking { app.repository.addBook("Corner shop") }
        waitFor("Corner shop")
        tap("Ledger")
        tapIcon("New person")
        type("Name", "Maya")
        tap("Add")
        waitFor("Nothing recorded yet")
        val maya = booksOf(app).first { it.name == "Maya" }
        assertEquals(BookKind.PERSON, maya.kind)
        runBlocking {
            app.repository.save(Entry(0, maya.id, false, 4_500, LocalDate.now().minusDays(9), 600, remark = "Cakes", due = LocalDate.now().minusDays(2)))
        }
        waitFor("Send reminder")
        tap("Send reminder")
        @Suppress("DEPRECATION")
        val text = shadowOf(screen.activity).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(text, text.startsWith("Hello Maya, a reminder that $45.00 is still to be paid. It was due on "))

        tap("Settle up")
        waitFor("New entry")
        waitFor("45")
        screen.onNodeWithText("Also add to a cash book").performScrollTo().performClick()
        tap("Corner shop")
        tap("Save")
        waitFor("Settled")
        assertEquals(listOf(true, false), entriesOf("Maya").sortedByDescending { it.date }.map { it.isIn })
        val cash = entriesOf("Corner shop").single()
        assertEquals(listOf(true, 4_500L, "Maya"), listOf(cash.isIn, cash.amountMinor, cash.party))
        assertTrue(screen.onAllNodesWithText("Settle up").fetchSemanticsNodes().isEmpty())
    }
}

@Config(sdk = [35])
class SpendingFlowTest : AppFlow() {
    @Test
    fun theFirstExpenseStartsAPersonalBookOutsideTheBusiness() {
        waitFor("Start your first book")
        tap("My spending")
        tapIcon("Add expense")
        waitFor("New entry")
        waitFor("Paid to")
        listOf("2", "5").forEach(::tap)
        tap("Done")
        // Scrolling to the chip itself would only move its own row sideways.
        screen.onNode(hasSetTextAction() and hasText("Payment mode")).performScrollTo()
        tap("Groceries")
        tap("Save")
        waitFor("Set a monthly limit")
        tap("Set a monthly limit")
        waitFor("Limit for the whole month")
        type("Most to spend each month", "20")
        tap("Save limit")
        waitFor("$5.00 over your limit of $20.00")
        val book = booksOf(app).single()
        assertEquals(BookKind.PERSONAL, book.kind)
        assertEquals("Groceries", entriesOf(book.name).single().category)
        tap("Books")
        waitFor("Start your first book")
        assertTrue(screen.onAllNodes(hasSetTextAction() and hasText("Name")).fetchSemanticsNodes().isEmpty())
    }
}
