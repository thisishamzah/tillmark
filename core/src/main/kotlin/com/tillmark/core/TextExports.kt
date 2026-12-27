package com.tillmark.core

import java.math.BigDecimal

object Csv {
    /** Starts with a byte order mark, without which Excel misreads accents and non-Latin names. */
    fun write(lines: List<LedgerLine>): String = buildString {
        append('\uFEFF')
        append("Date,Time,Party,Remark,Category,Payment mode,Cash in,Cash out,Balance\r\n")
        for ((entry, balance) in lines) {
            val time = "%02d:%02d".format(java.util.Locale.ROOT, entry.minuteOfDay / 60, entry.minuteOfDay % 60)
            val texts = listOf(entry.party, entry.remark, entry.category, entry.mode).map(::quote)
            val amount = plain(entry.amountMinor)
            val amounts = listOf(if (entry.isIn) amount else "", if (entry.isIn) "" else amount, plain(balance))
            append((listOf(entry.date.toString(), time) + texts + amounts).joinToString(",")).append("\r\n")
        }
    }

    private fun plain(minor: Long) = BigDecimal.valueOf(minor).movePointLeft(2).setScale(2).toPlainString()

    /** A leading apostrophe stops a spreadsheet from running typed text as a formula. */
    private fun quote(text: String): String {
        val safe = if (text.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'$text" else text
        return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }
}

object TextMessage {
    const val MAX_LINES = 30

    /** A chat message with the totals and the latest entries. [lines] arrive newest first. */
    fun write(bookName: String, subtitle: String, lines: List<LedgerLine>, money: (Long) -> String): String = buildString {
        val totals = Ledger.totals(lines.map { it.entry })
        appendLine(bookName)
        appendLine(subtitle)
        appendLine()
        appendLine("Cash in: ${money(totals.inMinor)}")
        appendLine("Cash out: ${money(totals.outMinor)}")
        appendLine("Net: ${money(totals.netMinor)}")
        appendLine()
        for ((entry, _) in lines.take(MAX_LINES)) {
            val details = listOf(entry.party, entry.remark).filter { it.isNotBlank() }.joinToString(", ")
                .ifEmpty { entry.category }
            val sign = if (entry.isIn) "+" else "-"
            appendLine(listOf(entry.date.toString(), sign + money(entry.amountMinor), details).filter { it.isNotEmpty() }.joinToString("  "))
        }
        val hidden = lines.size - MAX_LINES
        if (hidden > 0) appendLine(if (hidden == 1) "and 1 earlier entry" else "and $hidden earlier entries")
    }.trimEnd()
}
