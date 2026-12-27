package com.tillmark.app.data

import java.util.Currency
import java.util.Locale

data class CurrencyChoice(val code: String, val name: String, val symbol: String, val hasCents: Boolean)

object Currencies {
    /** Short symbols people use locally. Android often gives only the three-letter code for these. */
    private val localSymbols = mapOf(
        "USD" to "$", "EUR" to "€", "GBP" to "£", "INR" to "₹", "PKR" to "Rs", "BDT" to "৳", "LKR" to "Rs",
        "NPR" to "Rs", "AED" to "AED", "SAR" to "SAR", "NGN" to "₦", "KES" to "KSh", "GHS" to "GH₵", "ZAR" to "R",
        "EGP" to "E£", "TRY" to "₺", "JPY" to "¥", "CNY" to "¥", "KRW" to "₩", "PHP" to "₱", "IDR" to "Rp",
        "MYR" to "RM", "THB" to "฿", "VND" to "₫", "BRL" to "R$", "MXN" to "$", "CAD" to "$", "AUD" to "$",
        "NZD" to "$", "SGD" to "$", "CHF" to "CHF", "PLN" to "zł", "UAH" to "₴", "ILS" to "₪",
    )

    /** Every current currency by name, with the most used ones first. */
    fun all(locale: Locale = Locale.getDefault()): List<CurrencyChoice> {
        val common = localSymbols.keys.toList()
        return Currency.getAvailableCurrencies()
            .filter { it.defaultFractionDigits >= 0 && !it.getDisplayName(Locale.ENGLISH).contains(Regex("\\d{4}")) }
            .map { choice(it, locale) }
            .sortedWith(
                compareBy({ common.indexOf(it.code).let { at -> if (at < 0) Int.MAX_VALUE else at } }, { it.name }),
            )
    }

    fun local(locale: Locale): CurrencyChoice? =
        runCatching { Currency.getInstance(locale) }.getOrNull()?.let { choice(it, locale) }

    private fun choice(currency: Currency, locale: Locale) = CurrencyChoice(
        currency.currencyCode,
        currency.getDisplayName(locale),
        localSymbols[currency.currencyCode] ?: currency.getSymbol(locale),
        currency.defaultFractionDigits != 0,
    )
}
