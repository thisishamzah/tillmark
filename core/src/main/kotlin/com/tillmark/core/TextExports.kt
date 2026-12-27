package com.tillmark.core

import java.math.BigDecimal

/** Words for a report. A person's statement may be sent to them, so it avoids "you". */
class ReportWords(private val kind: BookKind) {
    private val isStatement = kind == BookKind.PERSON
    val inLabel = if (isStatement) "Received" else kind.inLabel
    val outLabel = if (isStatement) "Given" else kind.outLabel
    val balanceLabel = if (isStatement) "Still owed" else "Balance"

    /** In a statement a positive balance is what the person still has to pay. */
    fun balance(minor: Long) = if (isStatement) -minor else minor
}

/**
 * The figure a report ends with. [balanceMinor] is the person's whole balance, because the lines
 * may be filtered to, say, only what was given.
 */
fun closing(kind: BookKind, name: String, lines: List<LedgerLine>, balanceMinor: Long): Pair<String, Long> {
    if (kind != BookKind.PERSON) return "Net" to Ledger.totals(lines.map { it.entry }).netMinor
    return when {
        balanceMinor < 0 -> "$name owes" to -balanceMinor
        balanceMinor > 0 -> "Owed to $name" to balanceMinor
        else -> "All settled" to 0
    }
}

object Csv {
    /** Starts with a byte order mark, without which Excel misreads accents and non-Latin names. */
    fun write(lines: List<LedgerLine>, kind: BookKind = BookKind.BUSINESS): String = buildString {
        val words = ReportWords(kind)
        append('\uFEFF')
        append("Date,Time,Party,Remark,Category,Payment mode,${words.inLabel},${words.outLabel},${words.balanceLabel}\r\n")
        for ((entry, balance) in lines) {
            val time = "%02d:%02d".format(java.util.Locale.ROOT, entry.minuteOfDay / 60, entry.minuteOfDay % 60)
            val texts = listOf(entry.party, entry.remark, entry.category, entry.mode).map(::quote)
            val amount = plain(entry.amountMinor)
            val amounts = listOf(if (entry.isIn) amount else "", if (entry.isIn) "" else amount, plain(words.balance(balance)))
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
    fun write(
        bookName: String, subtitle: String, lines: List<LedgerLine>, kind: BookKind = BookKind.BUSINESS,
        balanceMinor: Long = lines.firstOrNull()?.balanceMinor ?: 0, money: (Long) -> String,
    ): String = buildString {
        val words = ReportWords(kind)
        val totals = Ledger.totals(lines.map { it.entry })
        appendLine(bookName)
        appendLine(subtitle)
        appendLine()
        appendLine("${words.inLabel}: ${money(totals.inMinor)}")
        appendLine("${words.outLabel}: ${money(totals.outMinor)}")
        closing(kind, bookName, lines, balanceMinor).let { (label, amount) -> appendLine("$label: ${money(amount)}") }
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
