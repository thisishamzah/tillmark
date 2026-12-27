package com.tillmark.core

import java.time.LocalDate
import java.time.YearMonth

data class CategorySpending(val name: String, val spentMinor: Long, val limitMinor: Long?) {
    val isOver: Boolean get() = limitMinor != null && spentMinor > limitMinor
}

/** The owner's own spending in the current month, against the limits they set. */
data class Spending(
    val spentMinor: Long,
    val limitMinor: Long?,
    /** Spending up to the same day last month, or null when nothing was recorded then. */
    val lastMonthMinor: Long?,
    val categories: List<CategorySpending>,
    val months: List<MonthTotals>,
    val daysLeft: Int,
) {
    val leftMinor: Long? get() = limitMinor?.minus(spentMinor)

    /** What can still be spent each day, today included, without passing the limit. */
    val leftPerDayMinor: Long? get() = leftMinor?.takeIf { it > 0 }?.div(daysLeft)

    companion object {
        /** The key under which the limit for the whole month is kept, beside the category ones. */
        const val WHOLE_MONTH = ""

        fun of(entries: List<Entry>, limits: Map<String, Long>, today: LocalDate): Spending {
            val month = YearMonth.from(today)
            val spent = entries.filterNot { it.isIn }
            val now = spent.filter { YearMonth.from(it.date) == month }
            val before = Overview.previousRange(Period.THIS_MONTH, today)!!.let { days -> spent.filter { it.date in days } }
            val byCategory = now.groupBy { it.category }.mapValues { (_, group) -> group.sumOf { it.amountMinor } }
            val names = byCategory.keys + limits.keys.filter { it != WHOLE_MONTH }
            return Spending(
                spentMinor = now.sumOf { it.amountMinor },
                limitMinor = limits[WHOLE_MONTH],
                lastMonthMinor = before.takeIf { it.isNotEmpty() }?.sumOf { it.amountMinor },
                categories = names.map { name ->
                    CategorySpending(name, byCategory[name] ?: 0, limits[name].takeIf { name != WHOLE_MONTH })
                }.sortedByDescending { it.spentMinor },
                months = Overview.months(entries, today),
                daysLeft = month.lengthOfMonth() - today.dayOfMonth + 1,
            )
        }
    }
}
