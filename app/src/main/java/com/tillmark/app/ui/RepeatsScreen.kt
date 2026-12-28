package com.tillmark.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import com.tillmark.core.Money
import com.tillmark.core.Repeat

/** Everything that adds itself, in every book, with the next one first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatsScreen(model: AppViewModel, onBack: () -> Unit) {
    val repeats by model.repeats.collectAsStateWithLifecycle()
    val books by model.books.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    var changing by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Repeating entries") },
                navigationIcon = { BarIcon(R.drawable.ic_back, "Back", onBack) }, colors = bandBarColors(),
            )
        },
    ) { padding ->
        val all = repeats ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (all.isEmpty()) {
                item {
                    EmptyNote("Nothing repeats yet", "When you add an entry such as rent or a salary, choose how often it repeats.")
                }
            }
            items(all.sortedBy { it.next }, key = { it.id }) { repeat ->
                val book = books?.firstOrNull { it.id == repeat.entry.bookId }
                RepeatRow(repeat, book?.name.orEmpty(), book?.kind ?: BookKind.BUSINESS, settings) { changing = repeat.id }
            }
        }
    }

    repeats?.firstOrNull { it.id == changing }?.let { repeat ->
        AmountDialog(
            repeat, settings, onDismiss = { changing = null },
            onStop = { changing = null; model.stopRepeat(repeat) },
        ) { amount ->
            changing = null
            model.changeRepeat(repeat.copy(entry = repeat.entry.copy(amountMinor = amount)))
        }
    }
}

@Composable
private fun RepeatRow(repeat: Repeat, bookName: String, kind: BookKind, settings: Settings, onClick: () -> Unit) {
    val entry = repeat.entry
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val label = if (entry.isIn) kind.inLabel else kind.outLabel
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                entry.remark.ifBlank { entry.party }.ifBlank { entry.category }.ifBlank { label },
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("${repeat.every.label}, next ${repeat.next.readable()}", style = MaterialTheme.typography.bodyMedium)
            Text(bookName, color = quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                settings.format(entry.amountMinor), style = MaterialTheme.typography.titleMedium.figures,
                color = LocalMoneyColors.current.let { if (entry.isIn) it.cashIn else it.cashOut },
            )
            Text(label, color = quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun AmountDialog(repeat: Repeat, settings: Settings, onDismiss: () -> Unit, onStop: () -> Unit, onSave: (Long) -> Unit) {
    var amount by rememberSaveable { mutableStateOf(Money.toInput(repeat.entry.amountMinor)) }
    val parsed = Money.parse(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change what repeats") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    amount, { amount = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Amount from now on") },
                    prefix = { if (settings.symbol.isNotEmpty()) Text(settings.symbol + " ") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text("Entries already added stay as they are.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSave(parsed!!) }, enabled = parsed != null) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onStop) { Text("Stop repeating", color = MaterialTheme.colorScheme.error) }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}
