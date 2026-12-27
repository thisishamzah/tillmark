package com.tillmark.app.data

import android.content.Context
import androidx.core.content.edit
import com.tillmark.core.Grouping
import com.tillmark.core.Money
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(val symbol: String, val grouping: Grouping) {
    fun format(minor: Long): String = Money.format(minor, symbol, grouping)
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state

    fun update(settings: Settings) {
        prefs.edit {
            putString("symbol", settings.symbol)
            putString("grouping", settings.grouping.name)
        }
        state.value = settings
    }

    private fun read(): Settings {
        val locale = Locale.getDefault()
        val localSymbol = runCatching { Currency.getInstance(locale).getSymbol(locale) }.getOrDefault("")
        val localGrouping = if (locale.country in LAKH_COUNTRIES) Grouping.LAKHS else Grouping.THOUSANDS
        return Settings(
            symbol = prefs.getString("symbol", null) ?: localSymbol,
            grouping = Grouping.entries.find { it.name == prefs.getString("grouping", null) } ?: localGrouping,
        )
    }

    private companion object {
        val LAKH_COUNTRIES = setOf("IN", "PK", "BD", "NP")
    }
}
