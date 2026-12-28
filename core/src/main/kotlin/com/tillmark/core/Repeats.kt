package com.tillmark.core

import java.time.LocalDate

enum class Every(val label: String) {
    WEEK("Every week"), MONTH("Every month"), YEAR("Every year");

    /** Always counted from the start, so a repeat on the 31st returns to the 31st after a short month. */
    fun date(start: LocalDate, times: Int): LocalDate = when (this) {
        WEEK -> start.plusWeeks(times.toLong())
        MONTH -> start.plusMonths(times.toLong())
        YEAR -> start.plusYears(times.toLong())
    }
}

/** An entry that adds itself again and again, such as rent or a salary. */
data class Repeat(
    val id: Long,
    val every: Every,
    val start: LocalDate,
    /** How many dates from [start] on are already dealt with, so none is ever added twice. */
    val done: Int,
    /** What to add. Its date is the start, and its due date moves along with each new date. */
    val entry: Entry,
) {
    val next: LocalDate get() = every.date(start, done)

    /** The entries that have come due by [today], and this repeat once they are added. */
    fun catchUp(today: LocalDate): Pair<List<Entry>, Repeat> {
        val wait = entry.due?.let { it.toEpochDay() - start.toEpochDay() }
        val dates = generateSequence(done) { it + 1 }.map { every.date(start, it) }.takeWhile { it <= today }.toList()
        return dates.map { date -> entry.copy(id = 0, date = date, due = wait?.let(date::plusDays)) } to copy(done = done + dates.size)
    }

    companion object {
        /** Repeats [entry], which is saved already. The first new one comes after [today], so the past is not filled in. */
        fun of(entry: Entry, every: Every, today: LocalDate): Repeat = Repeat(
            0, every, entry.date, generateSequence(1) { it + 1 }.first { every.date(entry.date, it) > today },
            entry.copy(id = 0, attachments = emptyList(), settlesId = null),
        )
    }
}
