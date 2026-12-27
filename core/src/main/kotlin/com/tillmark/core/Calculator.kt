package com.tillmark.core

/** The amount keypad: what the text becomes after each key. */
object Calculator {
    const val CLEAR = "C"
    const val BACKSPACE = "⌫"
    const val EQUALS = "="
    private const val OPERATORS = "+−×÷"
    private const val MAX_LENGTH = 40
    private const val MAX_WHOLE_DIGITS = 12

    fun press(text: String, key: String): String {
        val number = text.takeLastWhile { it.isDigit() || it == '.' }
        val next = when (key) {
            CLEAR -> ""
            BACKSPACE -> text.dropLast(1)
            EQUALS -> Money.parse(text)?.let(Money::toInput) ?: text
            "." -> when {
                '.' in number -> text
                number.isEmpty() -> text + "0."
                else -> "$text."
            }
            in OPERATORS -> {
                val before = text.trimEnd { it in OPERATORS || it == '.' }
                if (before.isEmpty()) "" else before + key
            }
            else -> addDigits(text, number, key)
        }
        return if (next.length > MAX_LENGTH) text else next
    }

    private fun addDigits(text: String, number: String, digits: String): String = when {
        '.' in number -> if (number.substringAfter('.').length + digits.length > 2) text else text + digits
        number.isEmpty() && digits == "00" -> text + "0"
        number == "0" -> text.dropLast(1) + digits.trimStart('0').ifEmpty { "0" }
        number.length + digits.length > MAX_WHOLE_DIGITS -> text
        else -> text + digits
    }
}
