package com.tillmark.core

import java.time.LocalDate

/** One unpaid entry worth a notification today. */
data class DueAlert(val name: String, val theyOwe: Boolean, val leftMinor: Long, val due: LocalDate)

object DueAlerts {
    /**
     * Each unpaid entry is raised the day before it is due, on the day, and once more a week later.
     * Days after [lastRun] are included, so a phone that was off does not miss one.
     */
    fun of(people: List<Pair<String, List<Entry>>>, lastRun: LocalDate, today: LocalDate): List<DueAlert> =
        people.flatMap { (name, entries) ->
            val unpaid = Debts.of(entries, today).unpaid
            entries.mapNotNull { entry ->
                val due = entry.due ?: return@mapNotNull null
                val left = unpaid[entry.id]?.takeIf { it > 0 } ?: return@mapNotNull null
                val isTime = listOf(due.minusDays(1), due, due.plusDays(7)).any { it > lastRun && it <= today }
                if (isTime) DueAlert(name, !entry.isIn, left, due) else null
            }
        }.sortedBy { it.due }
}
