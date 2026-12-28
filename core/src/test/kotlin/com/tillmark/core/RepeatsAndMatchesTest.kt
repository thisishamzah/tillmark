package com.tillmark.core

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class RepeatsAndMatchesTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun entry(id: Long, isIn: Boolean, minor: Long, daysAgo: Long, due: LocalDate? = null, settles: Long? = null) =
        Entry(id, 1, isIn, minor, today.minusDays(daysAgo), 600, due = due, settlesId = settles)

    @Test
    fun aMatchedPaymentClearsItsOwnInvoice() {
        val entries = listOf(entry(1, false, 100, 9), entry(2, false, 60, 8), entry(3, true, 60, 1, settles = 2))
        assertEquals(mapOf(1L to 100L, 2L to 0L), Debts.of(entries, today).unpaid)
    }

    @Test
    fun whatIsLeftOfAMatchedPaymentClearsTheOldest() {
        val entries = listOf(entry(1, false, 100, 9), entry(2, false, 60, 8), entry(3, true, 90, 1, settles = 2))
        assertEquals(mapOf(1L to 70L, 2L to 0L), Debts.of(entries, today).unpaid)
    }

    @Test
    fun aMatchToAMissingOrTurnedEntryIsIgnored() {
        val gone = listOf(entry(1, false, 100, 9), entry(3, true, 60, 1, settles = 2))
        assertEquals(mapOf(1L to 40L), Debts.of(gone, today).unpaid)
        assertEquals(mapOf(1L to 40L), Debts.of(gone.map { if (it.id == 3L) it.copy(settlesId = 3) else it }, today).unpaid)
    }

    @Test
    fun unpaidPartsStillAddUpWithAnyMatches() {
        val random = Random(11)
        repeat(1_000) {
            val count = random.nextLong(1, 20)
            val entries = (1L..count).map {
                entry(it, random.nextBoolean(), random.nextLong(1, 300), random.nextLong(0, 30), settles = random.nextLong(1, count + 3).takeIf { random.nextBoolean() })
            }
            val debt = Debts.of(entries, today)
            assertEquals(debt.balanceMinor, entries.sumOf { (debt.unpaid[it.id] ?: 0) * if (it.isIn) 1 else -1 })
            assertEquals(true, entries.all { (debt.unpaid[it.id] ?: 0) in 0..it.amountMinor })
        }
    }

    @Test
    fun monthEndRepeatsReturnToTheLastDay() {
        val rent = entry(5, false, 90_000, 0).copy(date = LocalDate.of(2027, 1, 31), due = LocalDate.of(2027, 2, 3))
        val repeat = Repeat.of(rent, Every.MONTH, LocalDate.of(2027, 1, 31))
        val (added, after) = repeat.catchUp(LocalDate.of(2027, 3, 31))
        assertEquals(listOf(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31)), added.map { it.date })
        assertEquals(listOf(LocalDate.of(2027, 3, 3), LocalDate.of(2027, 4, 3)), added.map { it.due })
        assertEquals(emptyList<Entry>(), after.catchUp(LocalDate.of(2027, 3, 31)).first)
        assertEquals(LocalDate.of(2027, 4, 30), after.next)
    }

    @Test
    fun aRepeatStartedFromAnOldEntryDoesNotFillInThePast() {
        assertEquals(LocalDate.of(2027, 1, 10), Repeat.of(entry(1, false, 5, 0).copy(date = LocalDate.of(2026, 8, 10)), Every.MONTH, today).next)
        val ahead = entry(1, false, 5, 0).copy(date = LocalDate.of(2027, 5, 1))
        assertEquals(LocalDate.of(2027, 5, 8), Repeat.of(ahead, Every.WEEK, today).next)
    }

    @Test
    fun alertsComeOnceForEachMoment() {
        val people = listOf(
            "Maya" to listOf(entry(1, false, 100, 9, today.plusDays(1)), entry(2, false, 70, 8, today.minusDays(3)), entry(3, true, 100, 1, settles = 1)),
            "Farm" to listOf(entry(4, true, 40, 9, today)),
            "Tom" to listOf(entry(5, false, 30, 9, today.minusDays(7))),
        )
        fun names(last: LocalDate) = DueAlerts.of(people, last, today).map { it.name to it.theyOwe }
        assertEquals("paid and quiet ones are left out", listOf("Tom" to true, "Farm" to false), names(today.minusDays(1)))
        assertEquals("a phone that was off catches up", listOf("Tom" to true, "Maya" to true, "Farm" to false), names(today.minusDays(5)))
        assertEquals(emptyList<Any>(), names(today))
    }
}
