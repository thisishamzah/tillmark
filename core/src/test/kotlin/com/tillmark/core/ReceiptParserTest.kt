package com.tillmark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun parse(text: String, monthFirst: Boolean = false) =
        ReceiptParser.parse(text.trimIndent().lines(), today, monthFirst)

    @Test
    fun `reads a till receipt`() {
        val facts = parse(
            """
            *** GREEN LANE MARKET ***
            12 High Street
            Tel 020 5550 1234
            Date: 14/11/2026 17:42
            Milk 2L            1.95
            Bread              2.40
            SUBTOTAL          14.35
            VAT 20%            2.87
            TOTAL             17.22
            CASH              20.00
            CHANGE             2.78
            """,
        )
        assertEquals(ReceiptFacts(1722, LocalDate.of(2026, 11, 14), "GREEN LANE MARKET"), facts)
    }

    @Test
    fun `prefers the grand total and handles lakh commas`() {
        val facts = parse("Tax Invoice\nNoor Traders\nTotal  1,10,000.00\nGST  18,000.00\nGrand Total Rs  1,28,000.00\n5 Dec 2026")
        assertEquals(ReceiptFacts(12_800_000, LocalDate.of(2026, 12, 5), "Noor Traders"), facts)
    }

    @Test
    fun `reads decimal commas and totals on the next row`() {
        assertEquals(123_456L, parse("Total\n1.234,56 €").amountMinor)
        assertEquals(1_250L, parse("TOTAL  12,50").amountMinor)
    }

    @Test
    fun `reads whole amounts beside a total word only`() {
        assertEquals(145_000L, parse("Karim Store\nTotal Rs 1,450\nOrder 88231").amountMinor)
        assertNull(parse("Karim Store\nOrder 88231").amountMinor)
    }

    @Test
    fun `falls back to the largest amount`() {
        assertEquals(2_599L, parse("Parking\n5.00\n25.99").amountMinor)
    }

    @Test
    fun `item counts and percentages are not totals`() {
        assertEquals(900L, parse("Total items 14\nTotal 9.00\nTotal discount 55.00").amountMinor)
        assertEquals(900L, parse("Service 12.50%\n9.00").amountMinor)
    }

    @Test
    fun `dates follow the country and never land in the future`() {
        assertEquals(LocalDate.of(2026, 4, 3), parse("03/04/2026").date)
        assertEquals(LocalDate.of(2026, 3, 4), parse("03/04/2026", monthFirst = true).date)
        assertEquals(LocalDate.of(2026, 11, 25), parse("11/25/26").date)
        assertEquals(LocalDate.of(2026, 1, 9), parse("January 9, 2026").date)
        assertEquals(LocalDate.of(2026, 2, 28), parse("2026-02-28 10:00").date)
        assertNull(parse("Best before 01/01/2030").date)
    }

    @Test
    fun `runs on one line of paper become one row`() {
        val rows = ReceiptParser.rows(
            listOf(
                TextRun("17.22", 400, 203, 480, 223), TextRun("Change", 10, 240, 90, 260),
                TextRun("TOTAL", 10, 200, 100, 220), TextRun("2.78", 400, 242, 480, 262),
            ),
        )
        assertEquals(listOf("TOTAL  17.22", "Change  2.78"), rows)
    }

    @Test
    fun `blank text gives nothing`() = assertTrue(parse("").isEmpty)

    @Test
    fun answersFromOutsideAreChecked() {
        val today = LocalDate.of(2026, 12, 27)
        assertEquals(
            ReceiptFacts(123_450, LocalDate.of(2026, 11, 14), "Green Lane Market"),
            ReceiptFacts.checked("1234.50", "2026-11-14", " Green  Lane\nMarket ", today),
        )
        for (total in listOf("0", "-5", "1,234.50", "2*3", "$12", "", "999999999999")) {
            assertEquals(total, null, ReceiptFacts.checked(total, null, null, today).amountMinor)
        }
        for (date in listOf("14/11/2026", "2027-05-01", "1999-01-01", "2026-02-30")) {
            assertEquals(date, null, ReceiptFacts.checked(null, date, null, today).date)
        }
        assertEquals(true, ReceiptFacts.checked(null, null, "  ", today).isEmpty)
    }
}
