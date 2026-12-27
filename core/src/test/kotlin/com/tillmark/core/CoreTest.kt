package com.tillmark.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class CoreTest {
    private val today = LocalDate.of(2026, 3, 31)

    private fun entry(
        id: Long, amount: Long, isIn: Boolean, date: LocalDate = today, minute: Int = 600,
        party: String = "", category: String = "", remark: String = "",
    ) = Entry(id, 1, isIn, amount, date, minute, party, remark, category)

    @Test
    fun `formats each grouping`() {
        assertEquals("$1,234,567.89", Money.format(123456789, "$"))
        assertEquals("₹12,34,567.89", Money.format(123456789, "₹", Grouping.LAKHS))
        assertEquals("5,00,000.00", Money.format(50000000, "", Grouping.LAKHS))
        assertEquals("1\u00A0000\u00A0000.00", Money.format(100000000, "", Grouping.SPACES))
        assertEquals("999.00", Money.format(99900, "", Grouping.LAKHS))
        assertEquals("-$0.05", Money.format(-5, "$"))
    }

    @Test
    fun `letter symbols get a gap and whole currencies drop empty cents`() {
        assertEquals("Rs\u00A01,250.00", Money.format(125000, "Rs"))
        assertEquals("-¥1,250", Money.format(-125000, "¥", hasCents = false))
        assertEquals("¥12.50", Money.format(1250, "¥", hasCents = false))
    }

    @Test
    fun `csv quotes commas and defuses formulas`() {
        val line = LedgerLine(entry(1, 12345, false, party = "A, \"B\"", remark = "=1+1"), -12345)
        val row = Csv.write(listOf(line)).split("\r\n")[1]
        assertEquals("2026-03-31,10:00,\"A, \"\"B\"\"\",'=1+1,,,,123.45,-123.45", row)
    }

    @Test
    fun `text message has totals and says what it leaves out`() {
        val entries = (1L..32L).map { entry(it, 100, true, party = "P$it") }
        val text = TextMessage.write("Shop", "All time", Ledger.lines(entries, EntryFilter(), today)) { Money.format(it, "$") }
        assertTrue(text.contains("Net: $32.00"))
        assertTrue(text.contains("P32") && !text.contains("P2\n"))
        assertTrue(text.endsWith("and 2 earlier entries"))
    }

    @Test
    fun `keypad builds sums and ignores keys that make no sense`() {
        fun typed(keys: String) = keys.split(' ').fold("") { text, key -> Calculator.press(text, key) }
        assertEquals("120+35.5", typed("1 2 0 + 3 5 . 5"))
        assertEquals("155.5", typed("1 2 0 + 3 5 . 5 ="))
        assertEquals("12×", typed("1 2 + − ×"))
        assertEquals("", typed("+ ÷"))
        assertEquals("0.25", typed(". 2 5 5 ."))
        assertEquals("5", typed("0 00 5"))
        assertEquals("100", typed("1 00 7 ⌫"))
        assertEquals("", typed("9 9 C"))
        assertEquals("7÷0", typed("7 ÷ 0 ="))
        assertEquals(12000L, Money.parse("120+"))
    }

    @Test
    fun `parses amounts and sums`() {
        assertEquals(125050L, Money.parse("1,250.50"))
        assertEquals(19100L, Money.parse("120+35.5*2"))
        assertEquals(3333L, Money.parse("100÷3"))
        assertEquals(30L, Money.parse("0.1+0.2"))
        assertEquals(700L, Money.parse("10−3"))
    }

    @Test
    fun `rejects what is not a positive amount`() {
        listOf("", "0", "abc", "5-9", "1/0", "1..2", "-5", "1000000000000").forEach {
            assertNull(it, Money.parse(it))
        }
    }

    @Test
    fun `input text survives a round trip`() {
        listOf(1L, 50L, 100L, 100000L, 123456789L).forEach { assertEquals(it, Money.parse(Money.toInput(it))) }
    }

    @Test
    fun `running balance follows the clock, not the order added`() {
        val entries = listOf(
            entry(1, 5000, isIn = false, minute = 700),
            entry(2, 20000, isIn = true, minute = 500),
            entry(3, 1000, isIn = true, date = today.minusDays(1)),
        )
        val lines = Ledger.lines(entries, EntryFilter(), today)
        assertEquals(listOf(1L, 2L, 3L), lines.map { it.entry.id })
        assertEquals(listOf(16000L, 21000L, 1000L), lines.map { it.balanceMinor })
        assertEquals(Ledger.totals(entries).netMinor, lines.first().balanceMinor)
    }

    @Test
    fun `a filter hides lines without changing their balance`() {
        val entries = listOf(entry(1, 10000, true, minute = 1), entry(2, 4000, false, minute = 2))
        val shown = Ledger.lines(entries, EntryFilter(isIn = false), today).single()
        assertEquals(6000L, shown.balanceMinor)
    }

    @Test
    fun `periods handle month ends`() {
        assertEquals(LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 28), Period.LAST_MONTH.range(today))
        assertEquals(LocalDate.of(2026, 3, 1)..today, Period.THIS_MONTH.range(today))
        assertEquals(LocalDate.of(2026, 3, 25)..today, Period.THIS_WEEK.range(today))
    }

    @Test
    fun `search covers text and amount`() {
        val e = entry(1, 125000, true, party = "Asha Traders", remark = "Advance")
        assertTrue(EntryFilter(query = "asha").matches(e, today))
        assertTrue(EntryFilter(query = "1,250").matches(e, today))
        assertTrue(!EntryFilter(query = "rent").matches(e, today))
    }

    @Test
    fun `days and breakdown add up to the totals`() {
        val entries = listOf(
            entry(1, 100, true, category = "Sales"),
            entry(2, 900, false, category = "Rent"),
            entry(3, 50, false, date = today.minusDays(2)),
        )
        val days = Ledger.days(Ledger.lines(entries, EntryFilter(), today))
        assertEquals(2, days.size)
        assertEquals(-850L, days.sumOf { it.totals.netMinor })
        val slices = Ledger.breakdown(entries, "No category") { it.category }
        assertEquals(listOf("Rent", "Sales", "No category"), slices.map { it.name })
    }

    @Test
    fun `workbook parts are well formed XML`() {
        val out = ByteArrayOutputStream()
        val line = LedgerLine(entry(1, 12345, true, party = "A & B <Ltd>\u0001"), 12345)
        Xlsx.write(out, listOf(line))
        val parts = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) parts[(zip.nextEntry ?: break).name] = zip.readBytes().decodeToString()
        }
        assertEquals(6, parts.size)
        parts.values.forEach {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it.byteInputStream())
        }
        val sheet = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("A &amp; B &lt;Ltd&gt;"))
        assertTrue(sheet.contains("<v>123.45</v>"))
        assertEquals(46112L, Xlsx.dateSerial(LocalDate.of(2026, 3, 31)))
    }
}
