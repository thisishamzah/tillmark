package com.tillmark.app.data

import android.content.Context
import androidx.core.content.edit
import com.tillmark.core.Grouping
import com.tillmark.core.Money
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [currencyCode] is empty when the person typed a symbol of their own. */
data class Settings(
    val symbol: String,
    val grouping: Grouping,
    val currencyCode: String = "",
    val hasCents: Boolean = true,
) {
    fun format(minor: Long): String = Money.format(minor, symbol, grouping, hasCents)

    fun with(currency: CurrencyChoice) =
        copy(symbol = currency.symbol, currencyCode = currency.code, hasCents = currency.hasCents)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state

    fun update(settings: Settings) {
        prefs.edit {
            putString("symbol", settings.symbol)
            putString("grouping", settings.grouping.name)
            putString("currency", settings.currencyCode)
            putBoolean("cents", settings.hasCents)
        }
        state.value = settings
    }

    private fun read(): Settings {
        val locale = Locale.getDefault()
        val grouping = Grouping.entries.find { it.name == prefs.getString("grouping", null) }
            ?: if (locale.country in LAKH_COUNTRIES) Grouping.LAKHS else Grouping.THOUSANDS
        val symbol = prefs.getString("symbol", null)
        if (symbol == null) {
            val start = Settings("", grouping)
            return Currencies.local(locale)?.let(start::with) ?: start
        }
        return Settings(symbol, grouping, prefs.getString("currency", null).orEmpty(), prefs.getBoolean("cents", true))
    }

    private companion object {
        val LAKH_COUNTRIES = setOf("IN", "PK", "BD", "NP")
    }
}
