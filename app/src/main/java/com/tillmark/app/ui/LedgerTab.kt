package com.tillmark.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tillmark.app.AppViewModel
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import com.tillmark.core.Debt
import com.tillmark.core.Debts
import com.tillmark.core.Entry
import java.time.LocalDate
import kotlin.math.abs

private class Person(val book: BookSummary, val debt: Debt)

private enum class Standing(val label: String, val includes: (Debt) -> Boolean) {
    ALL("All", { true }),
    OWES_YOU("Owes you", { it.owedToYouMinor > 0 }),
    YOU_OWE("You owe", { it.youOweMinor > 0 }),
    OVERDUE("Overdue", { it.overdueMinor > 0 }),
    SETTLED("Settled", { it.balanceMinor == 0L }),
}

/** Everyone with a running account, those with late payments first and then the largest debts. */
@Composable
fun LedgerTab(model: AppViewModel, books: List<BookSummary>, entries: List<Entry>, settings: Settings, onOpen: (Long) -> Unit) {
    var standing by rememberSaveable { mutableStateOf(Standing.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now()
    val people = remember(books, entries, today) {
        val byBook = entries.groupBy { it.bookId }
        books.filter { it.kind == BookKind.PERSON }
            .map { Person(it, Debts.of(byBook[it.id].orEmpty(), today)) }
            .sortedWith(
                compareByDescending<Person> { it.debt.overdueMinor > 0 }
                    .thenByDescending { abs(it.debt.balanceMinor) }.thenBy { it.book.name.lowercase() },
            )
    }
    val shown = people.filter { standing.includes(it.debt) && it.book.name.contains(query.trim(), ignoreCase = true) }
    val owed = Owed.of(books)
    val net = owed.toYouMinor - owed.byYouMinor
    val late = people.sumOf { if (it.debt.owedToYouMinor > 0) it.debt.overdueMinor else 0 }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Band(if (net < 0) "You owe more than you are owed, by" else "Still to come in, after what you owe", settings.format(abs(net))) {
                OwedRow(owed, settings)
                if (late > 0) {
                    Text(
                        "${settings.format(late)} owed to you is overdue", Modifier.padding(top = 12.dp),
                        color = LocalMoneyColors.current.marigold, style = MaterialTheme.typography.titleMedium.figures,
                    )
                }
            }
        }
        if (settings.alerts && people.any { it.debt.nextDue != null || it.debt.overdueSince != null }) {
            item { AlertsCard { model.updateSettings(settings.copy(alerts = false)) } }
        }
        if (people.isEmpty()) {
            item {
                EmptyNote(
                    "Nobody in your ledger yet",
                    "Add a customer, supplier or friend. Each entry then shows whether it has been paid.",
                )
            }
            return@LazyColumn
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Standing.entries.forEach { choice ->
                    val count = people.count { choice.includes(it.debt) }
                    FilterChip(standing == choice, { standing = choice }, { Text("${choice.label} $count") })
                }
            }
        }
        if (people.size > 5) item { FindField("Find a person", query) { query = it } }
        if (shown.isEmpty()) item { EmptyNote("Nobody here", "Choose another group to see more people.") }
        items(shown, key = { it.book.id }) { person ->
            val debt = person.debt
            val due = debt.overdueSince ?: debt.nextDue
            BookRow(
                person.book, due?.let { dueLabel(it, today).replaceFirstChar(Char::uppercase) } ?: countLabel(person.book),
                settings, isLate = debt.overdueSince != null,
            ) { onOpen(person.book.id) }
        }
    }
}
