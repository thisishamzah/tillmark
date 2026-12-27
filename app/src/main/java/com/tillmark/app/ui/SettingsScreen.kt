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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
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
            Text("Backup", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Text(
                "Your books live on this phone. A backup is one file with every book, entry and receipt photo. " +
                    "Keep it in your cloud drive or send it to another phone. Opening a backup adds its books " +
                    "next to the ones already here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button({ save.launch("Tillmark ${LocalDate.now()}.zip") }) { Text("Save a backup") }
            OutlinedButton({ open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Open a backup") }
        }
    }
}
