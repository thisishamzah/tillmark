package com.tillmark.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.tillmark.app.R
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import kotlin.math.abs

@Composable
fun BooksTab(books: List<BookSummary>, settings: Settings, onOpen: (Long) -> Unit, onOverview: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val cashBooks = books.filter { it.kind == BookKind.BUSINESS }
    val shown = cashBooks.filter { it.name.contains(query.trim(), ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item { Balances(cashBooks, Owed.of(books), settings, onOverview) }
        if (cashBooks.size > 5) item { FindField("Find a book", query) { query = it } }
        if (cashBooks.isEmpty()) {
            item {
                EmptyNote(
                    "Start your first book",
                    "Keep one book for each shop, job or truck. People who owe you go in the Ledger. It all stays on this phone.",
                )
            }
        } else if (shown.isEmpty()) {
            item { EmptyNote("No book matches", "Try a shorter name.") }
        }
        items(shown, key = { it.id }) { book -> BookRow(book, countLabel(book), settings) { onOpen(book.id) } }
    }
}

@Composable
fun FindField(hint: String, query: String, onChange: (String) -> Unit) = OutlinedTextField(
    query, onChange, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    placeholder = { Text(hint) }, leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) }, singleLine = true,
)

fun countLabel(book: BookSummary) = if (book.entryCount == 1) "1 entry" else "${book.entryCount} entries"

/** What everyone owes you, and what you owe everyone, kept apart because one does not pay for the other. */
data class Owed(val toYouMinor: Long, val byYouMinor: Long) {
    companion object {
        fun of(books: List<BookSummary>): Owed {
            val balances = books.filter { it.kind == BookKind.PERSON }.map { it.balanceMinor }
            return Owed(-balances.filter { it < 0 }.sum(), balances.filter { it > 0 }.sum())
        }
    }
}

/** Shown on every main screen, at zero too, so nothing owed is as plain as something owed. */
@Composable
fun OwedRow(owed: Owed, settings: Settings) {
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        BandFigure("Owed to you", settings.format(owed.toYouMinor))
        BandFigure("You owe", settings.format(owed.byYouMinor))
    }
}

/** The colored top of a main screen: one figure, then anything that belongs with it. */
@Composable
fun Band(label: String, amount: String, more: @Composable ColumnScope.() -> Unit) {
    val colors = LocalMoneyColors.current
    Column(Modifier.fillMaxWidth().background(colors.band).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text(label, color = colors.onBand.copy(alpha = 0.8f))
        Text(
            amount, color = colors.onBand, style = MaterialTheme.typography.displaySmall.figures,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        more()
    }
}

@Composable
private fun Balances(cashBooks: List<BookSummary>, owed: Owed, settings: Settings, onOverview: () -> Unit) {
    val colors = LocalMoneyColors.current
    Band("Across your business books", settings.format(cashBooks.sumOf { it.balanceMinor })) {
        OwedRow(owed, settings)
        if (cashBooks.any { it.entryCount > 0 }) {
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
fun BookRow(book: BookSummary, note: String, settings: Settings, isLate: Boolean = false, onClick: () -> Unit) {
    val isPerson = book.kind == BookKind.PERSON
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
                note, style = MaterialTheme.typography.bodyMedium,
                color = if (isLate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                settings.format(if (isPerson) abs(book.balanceMinor) else book.balanceMinor),
                style = MaterialTheme.typography.titleMedium.figures,
                color = balanceColor(book.balanceMinor, isPerson),
            )
            if (isPerson) {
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
    title: String, startName: String, startKind: BookKind, action: String, canChangeKind: Boolean = false,
    onDismiss: () -> Unit, onSave: (String, BookKind) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(startName) }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    val isPerson = kind == BookKind.PERSON
    fun setPerson(isPerson: Boolean) { kind = if (isPerson) BookKind.PERSON else BookKind.BUSINESS }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (canChangeKind && startKind != BookKind.PERSONAL) Row(
                    Modifier.fillMaxWidth().clickable { setPerson(!isPerson) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("For one customer or supplier")
                        Text(
                            "Keeps it in the Ledger, with what is owed.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(isPerson, ::setPerson)
                }
            }
        },
        confirmButton = { TextButton({ onSave(name, kind) }, enabled = name.isNotBlank()) { Text(action) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
