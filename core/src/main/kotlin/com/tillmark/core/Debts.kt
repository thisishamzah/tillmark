package com.tillmark.core

import java.time.LocalDate

/** What a book is for, with the words for money moving in each direction. */
enum class BookKind(val inLabel: String, val outLabel: String) {
    BUSINESS("Cash in", "Cash out"),

    /** Kept for one customer, supplier or friend. The balance is a debt, not a profit or loss. */
    PERSON("You got", "You gave"),

    /** The owner's own spending, kept apart from the business. */
    PERSONAL("Money in", "Spent"),
}

/** Where one person stands. A negative balance means they owe you. */
data class Debt(
    val balanceMinor: Long,
    /**
     * What is still unpaid of each entry, by entry id. Zero means it was paid later.
     * Entries that only paid off earlier ones are not listed.
     */
    val unpaid: Map<Long, Long>,
    val overdueMinor: Long,
    val overdueSince: LocalDate?,
    val nextDue: LocalDate?,
) {
    val owedToYouMinor: Long get() = maxOf(-balanceMinor, 0)
    val youOweMinor: Long get() = maxOf(balanceMinor, 0)
}

object Debts {
    /**
     * Works through one person's entries. A payment first clears the entry it was matched to.
     * Whatever is left of it, and every other payment, clears the oldest unpaid entries first.
     */
    fun of(entries: List<Entry>, today: LocalDate): Debt {
        val inOrder = entries.sortedWith(Ledger.oldestFirst)
        val byId = entries.associateBy { it.id }
        val open = entries.associateTo(mutableMapOf()) { it.id to it.amountMinor }
        val left = mutableMapOf<Long, Long>()
        for (payment in inOrder) {
            // The chosen entry may since have been deleted, moved or turned around.
            val target = payment.settlesId?.let(byId::get)?.takeIf { it.isIn != payment.isIn } ?: continue
            val paid = minOf(open.getValue(payment.id), open.getValue(target.id))
            open[payment.id] = open.getValue(payment.id) - paid
            open[target.id] = open.getValue(target.id) - paid
            left[target.id] = 0
        }
        // Everything waiting here runs in one direction, because the opposite direction clears it.
        val waiting = ArrayDeque<Entry>()
        for (entry in inOrder) {
            var rest = open.getValue(entry.id)
            while (rest > 0) {
                val oldest = waiting.firstOrNull()?.takeIf { it.isIn != entry.isIn } ?: break
                val unpaid = left.getValue(oldest.id)
                val paid = minOf(unpaid, rest)
                left[oldest.id] = unpaid - paid
                rest -= paid
                if (paid == unpaid) waiting.removeFirst()
            }
            if (rest > 0) {
                left[entry.id] = rest
                waiting.addLast(entry)
            }
        }
        val (late, coming) = waiting.filter { it.due != null }.partition { it.due!! < today }
        return Debt(
            balanceMinor = entries.sumOf { it.signedMinor },
            unpaid = left,
            overdueMinor = late.sumOf { left.getValue(it.id) },
            overdueSince = late.minOfOrNull { it.due!! },
            nextDue = coming.minOfOrNull { it.due!! },
        )
    }

    /** A polite message to send to someone who owes you. */
    fun reminder(name: String, debt: Debt, money: (Long) -> String, day: (LocalDate) -> String): String {
        val amount = money(debt.owedToYouMinor)
        val timing = when {
            debt.overdueSince != null && debt.overdueMinor == debt.owedToYouMinor -> " It was due on ${day(debt.overdueSince)}."
            debt.overdueSince != null -> " Of this, ${money(debt.overdueMinor)} was due on ${day(debt.overdueSince)}."
            debt.nextDue != null -> " The next payment is due on ${day(debt.nextDue)}."
            else -> ""
        }
        return "Hello $name, a reminder that $amount is still to be paid.$timing Thank you."
    }
}
