package com.tillmark.core

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtsTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun gave(id: Long, minor: Long, daysAgo: Long, due: LocalDate? = null, isIn: Boolean = false) =
        Entry(id, 1, isIn, minor, today.minusDays(daysAgo), 600, due = due)

    private fun got(id: Long, minor: Long, daysAgo: Long) = gave(id, minor, daysAgo, isIn = true)

    @Test
    fun paymentsClearTheOldestFirst() {
        val debt = Debts.of(listOf(gave(1, 100, 9), gave(2, 200, 8), got(3, 150, 5), gave(4, 40, 1)), today)
        assertEquals(mapOf(1L to 0L, 2L to 150L, 4L to 40L), debt.unpaid)
        assertEquals(190, debt.owedToYouMinor)
        assertEquals(0, debt.youOweMinor)
    }

    @Test
    fun payingTooMuchTurnsTheDebtAround() {
        val debt = Debts.of(listOf(gave(1, 100, 9), got(2, 130, 5)), today)
        assertEquals(mapOf(1L to 0L, 2L to 30L), debt.unpaid)
        assertEquals(30, debt.youOweMinor)
    }

    @Test
    fun onlyUnpaidEntriesCanBeOverdue() {
        val debt = Debts.of(
            listOf(gave(1, 100, 30, today.minusDays(20)), gave(2, 200, 20, today.minusDays(1)), gave(3, 50, 2, today), got(4, 160, 1)), today,
        )
        assertEquals(140, debt.overdueMinor)
        assertEquals(today.minusDays(1), debt.overdueSince)
        assertEquals("due today is not late yet", today, debt.nextDue)
        val settled = Debts.of(listOf(gave(1, 100, 30, today.minusDays(20)), got(2, 100, 1)), today)
        assertEquals(0, settled.overdueMinor)
        assertEquals(null, settled.overdueSince)
    }

    @Test
    fun unpaidPartsAlwaysAddUpToTheBalance() {
        val random = Random(7)
        repeat(500) {
            val entries = (1L..random.nextLong(1, 25)).map { gave(it, random.nextLong(1, 500), random.nextLong(0, 40), isIn = random.nextBoolean()) }
            val debt = Debts.of(entries, today)
            val signed = entries.sumOf { (debt.unpaid[it.id] ?: 0) * if (it.isIn) 1 else -1 }
            assertEquals(debt.balanceMinor, signed)
            assertTrue(entries.all { (debt.unpaid[it.id] ?: 0) in 0..it.amountMinor })
        }
    }

    @Test
    fun reminderAndStatementSuitThePersonReadingThem() {
        val entries = listOf(gave(1, 10_000, 9, today.minusDays(2)), gave(2, 5_000, 1))
        val text = Debts.reminder("Maya", Debts.of(entries, today), { Money.format(it, "$") }) { it.toString() }
        assertEquals("Hello Maya, a reminder that $150.00 is still to be paid. Of this, $100.00 was due on 2026-12-25. Thank you.", text)
        val lines = Ledger.lines(entries, EntryFilter(), today)
        val statement = TextMessage.write("Maya", "All time", lines, BookKind.PERSON) { Money.format(it, "$") }
        assertTrue(statement, statement.contains("Given: $150.00") && statement.contains("Maya owes: $150.00"))
        assertFalse(statement.contains("You"))
        assertTrue(Csv.write(lines, BookKind.PERSON).contains("Received,Given,Still owed\r\n"))
        assertTrue(Csv.write(lines, BookKind.PERSON).lines()[1].endsWith(",50.00,150.00"))
    }

    @Test
    fun spendingIsHeldAgainstItsLimits() {
        fun spent(minor: Long, date: LocalDate, category: String, isIn: Boolean = false) =
            Entry(0, 1, isIn, minor, date, 600, category = category)
        val entries = listOf(
            spent(6_000, today, "Food"), spent(2_000, today.withDayOfMonth(1), ""), spent(90_000, today, "Salary", isIn = true),
            spent(5_000, today.minusMonths(1), "Food"), spent(7_000, LocalDate.of(2026, 11, 30), "Food"),
        )
        val spending = Spending.of(entries, mapOf("" to 10_000, "Food" to 5_000, "Fun" to 3_000), today)
        assertEquals(8_000, spending.spentMinor)
        assertEquals(5_000L, spending.lastMonthMinor)
        assertEquals(5, spending.daysLeft)
        assertEquals(400L, spending.leftPerDayMinor)
        assertEquals(
            listOf(CategorySpending("Food", 6_000, 5_000), CategorySpending("", 2_000, null), CategorySpending("Fun", 0, 3_000)),
            spending.categories,
        )
        assertTrue(spending.categories[0].isOver)
        assertEquals(null, Spending.of(entries, mapOf("" to 100), today).leftPerDayMinor)
    }
}
