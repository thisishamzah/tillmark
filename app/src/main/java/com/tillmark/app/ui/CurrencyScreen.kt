package com.tillmark.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Currencies

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyScreen(model: AppViewModel, onBack: () -> Unit) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val all = remember { Currencies.all() }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = query.trim()
    val shown = all.filter {
        it.name.contains(needle, true) || it.code.contains(needle, true) || it.symbol.equals(needle, true)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Currency") },
                navigationIcon = { BarIcon(R.drawable.ic_back, "Back", onBack) },
                colors = bandBarColors(),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("Name, code or symbol") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                singleLine = true,
            )
            LazyColumn(Modifier.weight(1f)) {
                if (shown.isEmpty()) {
                    item { EmptyNote("No currency matches", "You can also type your own symbol in Settings.") }
                }
                items(shown, key = { it.code }) { currency ->
                    val isChosen = currency.code == settings.currencyCode
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .selectable(isChosen, role = Role.RadioButton) {
                                model.updateSettings(settings.with(currency))
                                onBack()
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(isChosen, null, Modifier.padding(end = 14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(currency.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                currency.code, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(currency.symbol, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
