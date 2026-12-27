package com.tillmark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class OverviewTest {
    private val today = LocalDate.of(2026, 3, 31)

    private fun entry(id: Long, book: Long, isIn: Boolean, amount: Long, date: LocalDate, category: String = "", party: String = "") =
        Entry(id, book, isIn, amount, date, 600, party, "", category)

    @Test
    fun `sums the period and compares it with the one before`() {
        val entries = listOf(
            entry(1, 1, true, 10_000, today, "Sales", "Maya"),
            entry(2, 2, false, 3_100, today.withDayOfMonth(2), "Rent", "Landlord"),
            entry(3, 1, false, 1_000, LocalDate.of(2026, 2, 28), "Rent"),
            entry(4, 1, true, 500, LocalDate.of(2025, 10, 1)),
            entry(5, 1, true, 99_999, today.plusDays(9)),
        )
        val overview = Overview.of(entries, Period.THIS_MONTH, today) { "Book $it" }
        assertEquals(Totals(10_000, 3_100, 2), overview.totals)
        assertEquals(1_000L, overview.previous!!.outMinor)
        assertEquals(100L, overview.spentPerDayMinor)
        assertEquals(listOf("Book 1", "Book 2"), overview.books.map { it.name })
        assertEquals("Landlord", overview.paidTo.single().name)
        assertEquals(2L, overview.biggestExpense!!.id)
        assertEquals(YearMonth.of(2025, 10), overview.months.first().month)
        assertEquals(500L, overview.months.first().totals.inMinor)
        assertEquals(6, overview.months.size)
    }

    @Test
    fun `a month in progress is compared with the same days`() {
        val middle = LocalDate.of(2026, 3, 10)
        assertEquals(LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 10), Overview.previousRange(Period.THIS_MONTH, middle))
        assertEquals(LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 28), Overview.previousRange(Period.THIS_MONTH, today))
        assertNull(Overview.previousRange(Period.ALL, today))
    }

    @Test
    fun `percent change`() {
        assertEquals(50, Overview.changePercent(150, 100))
        assertEquals(-25, Overview.changePercent(75, 100))
        assertNull(Overview.changePercent(10, 0))
    }

    @Test
    fun `an empty book gives zeros`() =
        assertEquals(0L, Overview.of(emptyList(), Period.ALL, today) { "" }.spentPerDayMinor)
}
