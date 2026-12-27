package com.tillmark.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksScreen(model: AppViewModel, onOpen: (Long) -> Unit, onOverview: () -> Unit, onSettings: () -> Unit) {
    val books by model.books.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tillmark") },
                actions = {
                    BarIcon(R.drawable.ic_chart, "Overview", onOverview)
                    BarIcon(R.drawable.ic_settings, "Settings", onSettings)
                },
                colors = bandBarColors(),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(painterResource(R.drawable.ic_plus), "New book") },
                text = { Text("New book") },
                containerColor = LocalMoneyColors.current.marigold,
                contentColor = Color(0xFF34102F),
            )
        },
    ) { padding ->
        val all = books ?: return@Scaffold
        val shown = all.filter { it.name.contains(query.trim(), ignoreCase = true) }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item { Balances(all, settings, onOverview) }
            if (all.size > 5) {
                item {
                    OutlinedTextField(
                        query, { query = it },
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        placeholder = { Text("Find a book") },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                        singleLine = true,
                    )
                }
            }
            if (all.isEmpty()) {
                item {
                    EmptyNote(
                        "Start your first book",
                        "Keep one book for each shop, job, truck or customer. Your books stay on this phone.",
                    )
                }
            } else if (shown.isEmpty()) {
                item { EmptyNote("No book matches", "Try a shorter name.") }
            }
            items(shown, key = { it.id }) { book -> BookRow(book, settings) { onOpen(book.id) } }
        }
    }

    if (adding) {
        BookDialog("New book", "", false, "Add", onDismiss = { adding = false }) { name, isPerson ->
            adding = false
            model.addBook(name, isPerson, onOpen)
        }
    }
}

@Composable
private fun Balances(books: List<BookSummary>, settings: Settings, onOverview: () -> Unit) {
    val colors = LocalMoneyColors.current
    val owed = books.filter { it.isPerson && it.balanceMinor < 0 }.sumOf { -it.balanceMinor }
    val owing = books.filter { it.isPerson && it.balanceMinor > 0 }.sumOf { it.balanceMinor }
    Column(Modifier.fillMaxWidth().background(colors.band).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text("Across your business books", color = colors.onBand.copy(alpha = 0.8f))
        Text(
            settings.format(books.filterNot { it.isPerson }.sumOf { it.balanceMinor }),
            color = colors.onBand, style = MaterialTheme.typography.displaySmall.figures,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (owed > 0 || owing > 0) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                BandFigure("Owed to you", settings.format(owed))
                BandFigure("You owe", settings.format(owing))
            }
        }
        if (books.any { it.entryCount > 0 }) {
            OutlinedButton(
                onOverview, Modifier.padding(top = 14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onBand),
                border = BorderStroke(1.dp, colors.onBand.copy(alpha = 0.6f)),
            ) { Text("See totals and trends") }
        }
    }
}

@Composable
fun BandFigure(label: String, amount: String) {
    val colors = LocalMoneyColors.current
    Column {
        Text(label, color = colors.onBand.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        Text(amount, color = colors.onBand, style = MaterialTheme.typography.titleMedium.figures)
    }
}

@Composable
private fun BookRow(book: BookSummary, settings: Settings, onClick: () -> Unit) {
    val colors = LocalMoneyColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                book.name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(book.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (book.entryCount == 1) "1 entry" else "${book.entryCount} entries",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                settings.format(if (book.isPerson) abs(book.balanceMinor) else book.balanceMinor),
                style = MaterialTheme.typography.titleMedium.figures,
                color = balanceColor(book.balanceMinor, book.isPerson),
            )
            if (book.isPerson) {
                Text(
                    debtLabel(book.balanceMinor), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 74.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** In a person's book, more cash out than in means they still owe you, which is not a loss. */
fun debtLabel(balanceMinor: Long): String = when {
    balanceMinor < 0 -> "Owes you"
    balanceMinor > 0 -> "You owe"
    else -> "Settled"
}

@Composable
fun balanceColor(balanceMinor: Long, isPerson: Boolean): Color {
    val good = if (isPerson) balanceMinor < 0 else balanceMinor > 0
    return when {
        balanceMinor == 0L -> MaterialTheme.colorScheme.onSurface
        good -> LocalMoneyColors.current.cashIn
        else -> LocalMoneyColors.current.cashOut
    }
}

@Composable
fun BookDialog(
    title: String, startName: String, startIsPerson: Boolean, action: String,
    onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(startName) }
    var isPerson by rememberSaveable { mutableStateOf(startIsPerson) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(
                    Modifier.fillMaxWidth().clickable { isPerson = !isPerson },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("For one customer or supplier")
                        Text(
                            "Shows the balance as what is owed.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(isPerson, { isPerson = it })
                }
            }
        },
        confirmButton = { TextButton({ onSave(name, isPerson) }, enabled = name.isNotBlank()) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
