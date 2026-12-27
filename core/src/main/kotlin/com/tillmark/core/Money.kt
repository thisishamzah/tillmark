package com.tillmark.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** How digits are grouped when an amount is shown. */
enum class Grouping(val sample: String) {
    THOUSANDS("1,234,567.00"),
    LAKHS("12,34,567.00"),
    SPACES("1 234 567.00"),
}

/** Amounts are whole minor units (cents, paise), so sums never pick up rounding errors. */
object Money {
    const val MAX_MINOR = 99_999_999_999_99L

    /** With [hasCents] false the decimals are left out, unless the amount really has some. */
    fun format(
        minor: Long, symbol: String = "", grouping: Grouping = Grouping.THOUSANDS, hasCents: Boolean = true,
    ): String {
        val digits = BigDecimal.valueOf(minor).abs().movePointLeft(2).setScale(2).toPlainString()
        val (whole, cents) = digits.split('.')
        val sign = if (minor < 0) "-" else ""
        // Symbols made of letters, such as Rs or CHF, need a gap before the digits.
        val gap = if (symbol.lastOrNull()?.isLetter() == true) "\u00A0" else ""
        val decimals = if (hasCents || cents != "00") ".$cents" else ""
        return "$sign$symbol$gap${group(whole, grouping)}$decimals"
    }

    /** The plain form used to refill the amount field, such as 1250 or 99.5. */
    fun toInput(minor: Long): String =
        BigDecimal.valueOf(minor).movePointLeft(2).stripTrailingZeros().toPlainString()

    private fun group(whole: String, grouping: Grouping): String {
        val separator = if (grouping == Grouping.SPACES) "\u00A0" else ","
        if (grouping != Grouping.LAKHS || whole.length <= 3) {
            return whole.reversed().chunked(3).joinToString(separator).reversed()
        }
        val head = whole.dropLast(3).reversed().chunked(2).joinToString(separator).reversed()
        return head + separator + whole.takeLast(3)
    }

    /**
     * Reads what the person typed, including sums such as `120+35.5*2`. An operator left at the
     * end is ignored, so `120+` counts as 120.
     * Returns null when the text is not a positive amount the app can store.
     */
    fun parse(text: String): Long? {
        val clean = text.filterNot { it.isWhitespace() || it == ',' }
            .replace('×', '*').replace('÷', '/').replace('−', '-')
            .trimEnd('+', '-', '*', '/')
        if (clean.isEmpty()) return null
        val value = runCatching { Expression(clean).evaluate() }.getOrNull() ?: return null
        val minor = value.movePointRight(2).setScale(0, RoundingMode.HALF_UP)
        if (minor.signum() <= 0 || minor > BigDecimal.valueOf(MAX_MINOR)) return null
        return minor.toLong()
    }

    fun isSum(text: String): Boolean = text.trim().drop(1).any { it in "+-*/×÷−" }

    private class Expression(private val source: String) {
        private var at = 0

        fun evaluate(): BigDecimal {
            val result = sum()
            require(at == source.length)
            return result
        }

        private fun sum(): BigDecimal {
            var left = product()
            while (at < source.length && source[at] in "+-") {
                val operator = source[at++]
                val right = product()
                left = if (operator == '+') left + right else left - right
            }
            return left
        }

        private fun product(): BigDecimal {
            var left = number()
            while (at < source.length && source[at] in "*/") {
                val operator = source[at++]
                val right = number()
                left = if (operator == '*') left * right else left.divide(right, MathContext.DECIMAL64)
            }
            return left
        }

        private fun number(): BigDecimal {
            val start = at
            while (at < source.length && (source[at] in '0'..'9' || source[at] == '.')) at++
            require(at - start in 1..20)
            return BigDecimal(source.substring(start, at))
        }
    }
}
