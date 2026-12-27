package com.tillmark.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class MonthTotals(val month: YearMonth, val totals: Totals)

data class Overview(
    val totals: Totals,
    /** The same stretch of time before this one, or null when there is nothing to compare with. */
    val previous: Totals?,
    val months: List<MonthTotals>,
    val spending: List<Slice>,
    val income: List<Slice>,
    val paidTo: List<Slice>,
    val receivedFrom: List<Slice>,
    val books: List<Slice>,
    val biggestExpense: Entry?,
    val spentPerDayMinor: Long,
) {
    companion object {
        const val MONTHS_SHOWN = 6

        fun of(entries: List<Entry>, period: Period, today: LocalDate, bookName: (Long) -> String): Overview {
            val range = period.range(today)?.let { it.start..minOf(it.endInclusive, today) }
            val shown = entries.filter { range == null || it.date in range }
            val before = previousRange(period, today)
            val earlier = before?.let { span -> entries.filter { it.date in span } }.orEmpty()
            val out = shown.filterNot { it.isIn }
            val totals = Ledger.totals(shown)
            val start = range?.start ?: shown.minOfOrNull { it.date } ?: today
            val end = range?.endInclusive ?: maxOf(today, start)
            val days = ChronoUnit.DAYS.between(start, end) + 1
            return Overview(
                totals = totals,
                previous = earlier.takeIf { it.isNotEmpty() }?.let(Ledger::totals),
                months = months(entries, today),
                spending = Ledger.breakdown(out, "No category") { it.category },
                income = Ledger.breakdown(shown.filter { it.isIn }, "No category") { it.category },
                paidTo = Ledger.breakdown(out.filter { it.party.isNotBlank() }, "") { it.party },
                receivedFrom = Ledger.breakdown(shown.filter { it.isIn && it.party.isNotBlank() }, "") { it.party },
                books = shown.groupBy { it.bookId }.map { (id, group) -> Slice(bookName(id), Ledger.totals(group)) }
                    .sortedByDescending { it.totals.inMinor + it.totals.outMinor },
                biggestExpense = out.maxByOrNull { it.amountMinor },
                spentPerDayMinor = totals.outMinor / days,
            )
        }

        /** The last few months up to this one, oldest first, including those with no entries. */
        fun months(entries: List<Entry>, today: LocalDate): List<MonthTotals> {
            val thisMonth = YearMonth.from(today)
            val byMonth = entries.groupBy { YearMonth.from(it.date) }
            return (MONTHS_SHOWN - 1L downTo 0L).map { back ->
                val month = thisMonth.minusMonths(back)
                MonthTotals(month, Ledger.totals(byMonth[month].orEmpty()))
            }
        }

        /** A month or year in progress is compared with the same days of the one before, not all of it. */
        fun previousRange(period: Period, today: LocalDate): ClosedRange<LocalDate>? = when (period) {
            Period.ALL -> null
            Period.TODAY -> today.minusDays(1)..today.minusDays(1)
            Period.YESTERDAY -> today.minusDays(2)..today.minusDays(2)
            Period.THIS_WEEK -> today.minusDays(13)..today.minusDays(7)
            Period.THIS_MONTH -> today.minusMonths(1).let { it.withDayOfMonth(1)..it }
            Period.LAST_MONTH -> today.minusMonths(2).let {
                it.withDayOfMonth(1)..it.with(TemporalAdjusters.lastDayOfMonth())
            }
            Period.THIS_YEAR -> today.minusYears(1).let { it.withDayOfYear(1)..it }
        }

        /** Null when there was nothing before, since growth from zero has no percentage. */
        fun changePercent(now: Long, before: Long): Int? =
            if (before == 0L) null else Math.round((now - before) * 100.0 / kotlin.math.abs(before)).toInt()
    }
}
