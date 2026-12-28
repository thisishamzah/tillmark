package com.tillmark.core

import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A photo or PDF kept with an entry. [file] is its name in the app's storage and [name] is what people see. */
data class Attachment(val file: String, val name: String) {
    val isPdf: Boolean get() = file.endsWith(".pdf")
}

/**
 * One line in a book. The date and time are the ones on the person's clock when the
 * money moved, so an entry stays on its day when the phone changes time zone.
 */
data class Entry(
    val id: Long,
    val bookId: Long,
    val isIn: Boolean,
    val amountMinor: Long,
    val date: LocalDate,
    val minuteOfDay: Int,
    val party: String = "",
    val remark: String = "",
    val category: String = "",
    val mode: String = "",
    val attachments: List<Attachment> = emptyList(),
    /** When a debt is meant to be paid. Only used in a person's book. */
    val due: LocalDate? = null,
    /** The entry this one pays, when the person chose it. Otherwise it pays the oldest first. */
    val settlesId: Long? = null,
) {
    val signedMinor: Long get() = if (isIn) amountMinor else -amountMinor
}

data class Totals(val inMinor: Long, val outMinor: Long, val count: Int) {
    val netMinor: Long get() = inMinor - outMinor
}

enum class Period(val label: String) {
    ALL("All time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("Last 7 days"),
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    THIS_YEAR("This year"),
    ;

    fun range(today: LocalDate): ClosedRange<LocalDate>? = when (this) {
        ALL -> null
        TODAY -> today..today
        YESTERDAY -> today.minusDays(1)..today.minusDays(1)
        THIS_WEEK -> today.minusDays(6)..today
        THIS_MONTH -> today.withDayOfMonth(1)..today.with(TemporalAdjusters.lastDayOfMonth())
        LAST_MONTH -> today.minusMonths(1).let {
            it.withDayOfMonth(1)..it.with(TemporalAdjusters.lastDayOfMonth())
        }
        THIS_YEAR -> today.withDayOfYear(1)..today.with(TemporalAdjusters.lastDayOfYear())
    }
}

data class EntryFilter(
    val query: String = "",
    val period: Period = Period.ALL,
    val customRange: ClosedRange<LocalDate>? = null,
    val isIn: Boolean? = null,
    val party: String? = null,
    val category: String? = null,
    val mode: String? = null,
) {
    val isActive: Boolean get() = this != EntryFilter()

    fun matches(entry: Entry, today: LocalDate): Boolean {
        val range = customRange ?: period.range(today)
        return (range == null || entry.date in range) &&
            (isIn == null || entry.isIn == isIn) &&
            (party == null || entry.party == party) &&
            (category == null || entry.category == category) &&
            (mode == null || entry.mode == mode) &&
            matchesQuery(entry)
    }

    private fun matchesQuery(entry: Entry): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        val texts = listOf(entry.party, entry.remark, entry.category, entry.mode)
        return texts.any { it.contains(needle, ignoreCase = true) } ||
            Money.toInput(entry.amountMinor).startsWith(needle.replace(",", ""))
    }
}

data class LedgerLine(val entry: Entry, val balanceMinor: Long)

data class LedgerDay(val date: LocalDate, val totals: Totals, val lines: List<LedgerLine>)

data class Slice(val name: String, val totals: Totals)

object Ledger {
    internal val oldestFirst = compareBy<Entry>({ it.date }, { it.minuteOfDay }, { it.id })

    fun totals(entries: List<Entry>): Totals = Totals(
        inMinor = entries.filter { it.isIn }.sumOf { it.amountMinor },
        outMinor = entries.filterNot { it.isIn }.sumOf { it.amountMinor },
        count = entries.size,
    )

    /**
     * Newest first, each line with the book's balance after it. The balance is worked out
     * over the whole book before filtering, so a filter never changes the figure on a line.
     */
    fun lines(entries: List<Entry>, filter: EntryFilter, today: LocalDate): List<LedgerLine> {
        var balance = 0L
        return entries.sortedWith(oldestFirst)
            .map { entry ->
                balance += entry.signedMinor
                LedgerLine(entry, balance)
            }
            .filter { filter.matches(it.entry, today) }
            .asReversed()
    }

    fun days(lines: List<LedgerLine>): List<LedgerDay> =
        lines.groupBy { it.entry.date }.map { (date, dayLines) ->
            LedgerDay(date, totals(dayLines.map { it.entry }), dayLines)
        }

    /** Largest movement first. Entries with no name for [key] are grouped under [blank]. */
    fun breakdown(entries: List<Entry>, blank: String, key: (Entry) -> String): List<Slice> =
        entries.groupBy { key(it).ifBlank { blank } }
            .map { (name, group) -> Slice(name, totals(group)) }
            .sortedByDescending { it.totals.inMinor + it.totals.outMinor }
}
