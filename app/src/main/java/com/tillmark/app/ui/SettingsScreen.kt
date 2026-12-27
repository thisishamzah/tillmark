package com.tillmark.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Settings
import com.tillmark.core.Grouping
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(model: AppViewModel, onCurrency: () -> Unit, onBack: () -> Unit) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        it?.let(model::exportBackup)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::importBackup)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { BarIcon(R.drawable.ic_back, "Back", onBack) },
                colors = bandBarColors(),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Amounts", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onCurrency, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                val code = settings.currencyCode
                Text(if (code.isEmpty()) "Choose a currency" else "Currency: $code (${settings.symbol})")
            }
            OutlinedTextField(
                settings.symbol,
                { model.updateSettings(settings.copy(symbol = it.take(5), currencyCode = "", hasCents = true)) },
                Modifier.fillMaxWidth(), label = { Text("Or type your own symbol") }, singleLine = true,
            )
            Column {
                Grouping.entries.forEach { grouping ->
                    val choose = { model.updateSettings(settings.copy(grouping = grouping)) }
                    Row(Modifier.fillMaxWidth().clickable(onClick = choose), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(settings.grouping == grouping, choose)
                        Text(grouping.sample, style = MaterialTheme.typography.bodyLarge.figures)
                    }
                }
            }
            ReceiptReading(model, settings)
            Text("Backup", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Text(
                "Your books live on this phone. A backup is one file with every book, entry and attached file, " +
                    "but not your API key. " +
                    "Keep it in your cloud drive or send it to another phone. Opening a backup adds its books " +
                    "next to the ones already here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button({ save.launch("Tillmark ${LocalDate.now()}.zip") }) { Text("Save a backup") }
            OutlinedButton({ open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Open a backup") }
        }
    }
}

@Composable
private fun ReceiptReading(model: AppViewModel, settings: Settings) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Reading receipts", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
    ReadingChoice(
        !settings.readsOnline, "On this phone", "Free, works offline, and receipts never leave the phone. Best with clear print.",
    ) { model.updateSettings(settings.copy(readsOnline = false)) }
    ReadingChoice(
        settings.readsOnline, "Online with Claude",
        "Likely better with creased, faded or handwritten receipts. Every photo or PDF you add to an entry is sent to " +
            "Anthropic, the company behind Claude, which may keep it for up to 30 days. Each one is charged to your own Claude account.",
    ) { model.updateSettings(settings.copy(readsOnline = true)) }
    if (!settings.readsOnline) return

    val ending by model.claudeKeyEnding.collectAsStateWithLifecycle()
    if (ending != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("API key ending in $ending", Modifier.weight(1f))
            TextButton(model::removeClaudeKey) { Text("Remove") }
        }
    } else {
        // Not kept when the screen is recreated, so the key is never written to Android's saved state.
        val key = remember { TextFieldState() }
        Text(
            "You need an API key from platform.claude.com. Set a monthly spending limit there too. The key is stored " +
                "encrypted on this phone.",
            color = quiet,
        )
        OutlinedSecureTextField(key, Modifier.fillMaxWidth(), label = { Text("Claude API key") })
        val typed = key.text.toString().trim()
        Button({ model.saveClaudeKey(typed) }, enabled = typed.isNotEmpty()) { Text("Save key") }
    }
}

@Composable
private fun ReadingChoice(isChosen: Boolean, title: String, body: String, onChoose: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(isChosen, role = Role.RadioButton, onClick = onChoose)) {
        RadioButton(isChosen, null, Modifier.padding(12.dp))
        Column(Modifier.padding(vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
