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
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.Switch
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
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(model: AppViewModel, onCurrency: () -> Unit, onRepeats: () -> Unit, onBack: () -> Unit) {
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
            Text("Every day", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Alerts(model, settings)
            OutlinedButton(onRepeats, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Repeating entries") }
            Text("Lock", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Lock(model, settings)
            AutomaticBackup(model)
            Text("Backup by hand", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
            Text(
                "One file with every book, entry and attached file, but not your API key. Opening a backup, also an " +
                    "automatic one, adds its books next to the ones already here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button({ save.launch("Tillmark ${LocalDate.now()}.zip") }) { Text("Save a backup") }
            OutlinedButton({ open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Open a backup") }
            ReceiptReading(model, settings)
        }
    }
}

@Composable
private fun SwitchRow(title: String, body: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(isOn, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(isOn, null)
    }
}

@Composable
private fun Alerts(model: AppViewModel, settings: Settings) {
    val (isAllowed, ask) = rememberNotificationAccess()
    SwitchRow(
        "Tell me when money is due",
        if (settings.alerts && !isAllowed) "Android is blocking notifications from Tillmark. Turn this on to allow them."
        else "The day before, on the day, and a week later if it is still unpaid. Usually in the morning.",
        settings.alerts && isAllowed,
    ) { isOn ->
        model.updateSettings(settings.copy(alerts = isOn))
        if (isOn && !isAllowed) ask()
    }
}

@Composable
private fun Lock(model: AppViewModel, settings: Settings) {
    val canLock = model.canLock()
    val change = rememberPhoneCheck("Change the app lock", model::show) {
        model.settings.value.let { model.updateSettings(it.copy(locks = !it.locks)) }
    }
    SwitchRow(
        "Lock Tillmark",
        when {
            !canLock && settings.locks -> "The lock does nothing until this phone has a screen lock of its own again."
            !canLock -> "Set a PIN, pattern or fingerprint in your phone's settings first."
            else -> "Asks for your phone's fingerprint, face or PIN after 30 seconds away."
        },
        settings.locks,
    ) {
        if (canLock) change() else if (settings.locks) model.updateSettings(settings.copy(locks = false)) else {
            model.show("This phone has no screen lock yet")
        }
    }
}

@Composable
private fun AutomaticBackup(model: AppViewModel) {
    val state by model.autoBackup.collectAsStateWithLifecycle()
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        it?.let(model::startAutoBackup)
    }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val pick = { choose.launch("Tillmark automatic backup.zip") }
    Text("Automatic backup", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
    val now = state
    if (now == null) {
        Text(
            "Saves everything to one file each day, so a lost phone doesn't mean lost books. On the next screen, open the " +
                "menu and choose Google Drive or another cloud drive, not this phone.",
            color = quiet,
        )
        Button(pick) { Text("Choose where to keep it") }
        return
    }
    val saved = now.savedAt?.atZone(ZoneId.systemDefault())
        ?.let { "Last saved: ${it.toLocalDate().readable()}, ${readableTime(it.hour * 60 + it.minute)}." }
    Text(now.name, style = MaterialTheme.typography.bodyLarge)
    if (saved != null) Text(saved, color = quiet)
    val problem = when {
        now.hasFailed -> "The last try didn't work. If this goes on, choose the place again."
        now.isOnThisPhone -> "This file is on this phone, so losing the phone loses it too. Choose a cloud drive instead."
        else -> null
    }
    if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
    Text("Anyone who can open that file can read your books.", color = quiet, style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(model::backUpNow) { Text("Back up now") }
        OutlinedButton(pick) { Text("Change place") }
    }
    TextButton(model::stopAutoBackup) { Text("Stop automatic backup") }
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
