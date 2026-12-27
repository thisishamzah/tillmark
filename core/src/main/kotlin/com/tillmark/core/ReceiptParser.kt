package com.tillmark.core

import java.time.LocalDate
import java.time.Month
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A run of text found in a picture, with its place in it. */
data class TextRun(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
    val middle: Int get() = (top + bottom) / 2
}

data class ReceiptFacts(val amountMinor: Long?, val date: LocalDate?, val shop: String?) {
    val isEmpty: Boolean get() = amountMinor == null && date == null && shop == null

    companion object {
        private val plainAmount = Regex("\\d{1,11}(\\.\\d{1,3})?")

        /** Checks an answer from outside the app. Any part that does not make sense is left out. */
        fun checked(total: String?, date: String?, shop: String?, today: LocalDate) = ReceiptFacts(
            total?.trim()?.takeIf(plainAmount::matches)?.let(Money::parse),
            date?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }?.takeIf { isLikely(it, today) },
            shop?.replace(Regex("\\s+"), " ")?.trim()?.take(60)?.ifEmpty { null },
        )

        internal fun isLikely(date: LocalDate, today: LocalDate) = date <= today.plusDays(1) && date > today.minusYears(10)
    }
}

/** Finds the total, date and shop in the text of a receipt. Its answers are guesses for a person to check. */
object ReceiptParser {
    private val totalWords = listOf(
        Regex("grand\\s*total|total\\s*(amount\\s*)?(due|payable|paid)|amount\\s*(due|payable|paid)|balance\\s*due|net\\s*(total|payable|amount)|to\\s*pay\\b"),
        Regex("\\btotal\\b"),
        Regex("\\bamount\\b|\\bbalance\\b"),
    )
    private val notTheTotal = Regex(
        "sub\\s*-?\\s*total|total\\s*(items?|qty|quantity|tax|vat|gst|savings?|saved|discount|points)|(tax|vat|gst|discount|savings?)\\s*total|\\bchange\\b|\\btender(ed)?\\b",
    )
    private val amount = Regex("(?<![\\d.,/:-])\\d{1,3}(?:[., ]\\d{2,3})*[.,]\\d{2}(?![\\d/:%-]|[.,]\\d|\\s*%)|(?<![\\d.,/:-])\\d+[.,]\\d{2}(?![\\d/:%-]|[.,]\\d|\\s*%)")
    private val wholeAmount = Regex("(?<![\\d.,/:-])(?:\\d{1,3}(?:,\\d{2,3})+|\\d{1,9})(?![\\d/:%-]|[.,]\\d|\\s*%)")
    private val notAShop = Regex(
        "receipt|invoice|\\btax\\b|\\bvat\\b|\\bgst|welcome|thank|\\btel\\b|phone|www\\.|http|@|\\bdate\\b|\\btime\\b|cashier|customer|order|\\btotal\\b|\\btable\\b|copy|original|duplicate",
    )

    /** Puts runs that sit side by side back on one row, so a label meets its amount across the page. */
    fun rows(runs: List<TextRun>): List<String> {
        val rows = mutableListOf<MutableList<TextRun>>()
        for (run in runs.sortedBy { it.middle }) {
            val row = rows.lastOrNull()?.takeIf { row ->
                val last = row.last()
                abs(run.middle - row.map { it.middle }.average()) < min(run.height, last.height).coerceAtLeast(2) * 0.6
            }
            if (row != null) row += run else rows += mutableListOf(run)
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString("  ") { it.text.trim() } }
    }

    /** [monthFirst] settles dates such as 03/04/2026, which countries read in different ways. */
    fun parse(rows: List<String>, today: LocalDate, monthFirst: Boolean): ReceiptFacts =
        ReceiptFacts(findTotal(rows), findDate(rows, today, monthFirst), findShop(rows))

    private fun findTotal(rows: List<String>): Long? {
        val lower = rows.map { it.lowercase() }
        for (words in totalWords) {
            val found = lower.indices.filter { words.containsMatchIn(lower[it]) && !notTheTotal.containsMatchIn(lower[it]) }
                .mapNotNull { at ->
                    val label = words.find(lower[at])!!
                    val after = lower[at].substring(label.range.last + 1)
                    amounts(after, allowWhole = true).lastOrNull()
                        ?: lower.getOrNull(at + 1)?.takeIf { next -> next.none(Char::isLetter) }
                            ?.let { amounts(it, allowWhole = true).lastOrNull() }
                }
            if (found.isNotEmpty()) return found.max()
        }
        return lower.filterNot { notTheTotal.containsMatchIn(it) || it.contains("cash") }
            .flatMap { amounts(it, allowWhole = false) }.maxOrNull()
    }

    private fun amounts(text: String, allowWhole: Boolean): List<Long> {
        val exact = amount.findAll(text).mapNotNull { toMinor(it.value) }.toList()
        if (exact.isNotEmpty() || !allowWhole) return exact
        return wholeAmount.findAll(text).mapNotNull { Money.parse(it.value) }.toList()
    }

    /** The last separator is the decimal one, so 1,234.56 and 1.234,56 read the same. */
    private fun toMinor(text: String): Long? {
        val digits = text.filter(Char::isDigit)
        return digits.toLongOrNull()?.takeIf { it in 1..Money.MAX_MINOR }
    }

    private val yearFirst = Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b")
    private val yearLast = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2}|\\d{2})\\b")
    private const val MONTHS = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*"
    private val dayName = Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?[\\s.,-]*$MONTHS[\\s.,'-]*(20\\d{2}|\\d{2})\\b")
    private val nameDay = Regex("\\b$MONTHS[\\s.-]*(\\d{1,2})(?:st|nd|rd|th)?[\\s.,'-]+(20\\d{2}|\\d{2})\\b")

    private fun findDate(rows: List<String>, today: LocalDate, monthFirst: Boolean): LocalDate? {
        fun date(year: String, month: Int, day: String): LocalDate? = runCatching {
            LocalDate.of(year.toInt().let { if (it < 100) it + 2000 else it }, month, day.toInt())
        }.getOrNull()?.takeIf { ReceiptFacts.isLikely(it, today) }

        fun month(name: String) = Month.entries.first { it.name.lowercase().startsWith(name) }.value

        for (row in rows.map { it.lowercase() }) {
            yearFirst.find(row)?.destructured?.let { (y, m, d) -> date(y, m.toInt(), d)?.let { return it } }
            dayName.find(row)?.destructured?.let { (d, m, y) -> date(y, month(m), d)?.let { return it } }
            nameDay.find(row)?.destructured?.let { (m, d, y) -> date(y, month(m), d)?.let { return it } }
            yearLast.find(row)?.destructured?.let { (a, b, y) ->
                val dayFirstDate = date(y, b.toInt(), a)
                val monthFirstDate = date(y, a.toInt(), b)
                (if (monthFirst) monthFirstDate ?: dayFirstDate else dayFirstDate ?: monthFirstDate)?.let { return it }
            }
        }
        return null
    }

    private fun findShop(rows: List<String>): String? = rows.take(6).map { it.trim() }.firstOrNull { row ->
        val letters = row.count(Char::isLetter)
        letters >= 3 && letters >= row.count(Char::isDigit) * 2 && !notAShop.containsMatchIn(row.lowercase())
    }?.replace(Regex("\\s+"), " ")?.trim { !it.isLetterOrDigit() && it != ')' }?.take(max(1, 60))
}
