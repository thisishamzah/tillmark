package com.tillmark.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import com.tillmark.core.CategorySpending
import com.tillmark.core.Entry
import com.tillmark.core.EntryFilter
import com.tillmark.core.Ledger
import com.tillmark.core.Money
import com.tillmark.core.Overview
import com.tillmark.core.Spending
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.flowOf

/** The dialog marks a limit for a category that is still to be named with this. */
private const val NEW_CATEGORY = "\n"

/** The owner's own expenses, kept out of the business figures. [book] is null until the first one. */
@Composable
fun SpendingTab(
    model: AppViewModel, book: BookSummary?, books: List<BookSummary>, allEntries: List<Entry>, owed: Owed,
    settings: Settings, onChoose: (Long) -> Unit, onOpen: (Long) -> Unit, onEdit: (Entry) -> Unit,
) {
    val limits by remember(book?.id) { book?.let { model.limits(it.id) } ?: flowOf(emptyMap()) }
        .collectAsStateWithLifecycle(emptyMap())
    var limiting by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    val entries = remember(allEntries, book?.id) { allEntries.filter { it.bookId == book?.id } }
    val spending = remember(entries, limits, today) { Spending.of(entries, limits, today) }
    val recent = remember(entries, today) { Ledger.lines(entries, EntryFilter(), today).take(5) }
    val side = Modifier.padding(horizontal = 16.dp)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Band("You spent this month", settings.format(spending.spentMinor)) {
                if (book != null) MonthLimit(spending, settings) { limiting = Spending.WHOLE_MONTH }
                OwedRow(owed, settings)
            }
        }
        if (book == null || entries.isEmpty()) {
            item {
                EmptyNote(
                    "Keep your own spending apart",
                    "Groceries, rent and other costs of your own go here, so they never mix with your business books.",
                )
            }
        }
        if (book == null) return@LazyColumn
        if (books.size > 1) {
            item {
                Box(side.padding(top = 8.dp)) { Picker(book.name, true, books.map { it.name to { onChoose(it.id) } }) }
            }
        }
        spending.lastMonthMinor?.let { before ->
            Overview.changePercent(spending.spentMinor, before)?.let { percent ->
                item {
                    Text(
                        if (percent == 0) "About the same as these days last month." else
                            "${abs(percent)}% ${if (percent > 0) "more" else "less"} than the same days last month, when you spent ${settings.format(before)}.",
                        side.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        item { Text("By category", side.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge) }
        items(spending.categories, key = { "category-${it.name}" }) { category ->
            CategoryRow(category, settings) { limiting = category.name }
        }
        item { TextButton({ limiting = NEW_CATEGORY }, Modifier.padding(horizontal = 4.dp)) { Text("Limit another category") } }
        if (entries.isNotEmpty()) {
            item { Box(side.padding(top = 16.dp)) { Months(spending.months, settings) } }
            item { Text("Latest", side.padding(top = 24.dp), style = MaterialTheme.typography.titleLarge) }
            items(recent, key = { it.entry.id }) { line ->
                EntryRow(line, BookKind.PERSONAL, settings, null, today) { onEdit(line.entry) }
            }
            item { TextButton({ onOpen(book.id) }, Modifier.padding(horizontal = 4.dp)) { Text("See all entries") } }
        }
    }

    val target = limiting
    if (target != null && book != null) {
        LimitDialog(target, limits, settings, onDismiss = { limiting = null }) { category, amount ->
            limiting = null
            model.setLimit(book.id, category, amount)
        }
    }
}

@Composable
private fun MonthLimit(spending: Spending, settings: Settings, onChange: () -> Unit) {
    val colors = LocalMoneyColors.current
    val limit = spending.limitMinor
    if (limit != null) {
        val left = limit - spending.spentMinor
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LimitBar(spending.spentMinor, limit, colors.marigold, colors.onBand.copy(alpha = 0.25f))
            val perDay = spending.leftPerDayMinor
            Text(
                when {
                    left < 0 -> "${settings.format(-left)} over your limit of ${settings.format(limit)}"
                    perDay == null -> "You have reached your limit of ${settings.format(limit)}"
                    else -> "${settings.format(left)} left of ${settings.format(limit)}, or ${settings.format(perDay)} a day"
                },
                color = if (left < 0) colors.marigold else colors.onBand, style = MaterialTheme.typography.bodyLarge.figures,
            )
        }
    }
    OutlinedButton(
        onChange, Modifier.padding(top = 10.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onBand),
    ) { Text(if (limit == null) "Set a monthly limit" else "Change limit") }
}

@Composable
private fun CategoryRow(category: CategorySpending, settings: Settings, onLimit: () -> Unit) {
    val hasName = category.name.isNotBlank()
    val limit = category.limitMinor
    val row = if (hasName) Modifier.clickable(onClickLabel = "Set a limit", onClick = onLimit) else Modifier
    Column(
        row.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                category.name.ifBlank { "No category" }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(settings.format(category.spentMinor), style = MaterialTheme.typography.titleMedium.figures)
        }
        if (limit != null) {
            val late = MaterialTheme.colorScheme.error
            LimitBar(
                category.spentMinor, limit, if (category.isOver) late else MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.surfaceVariant,
            )
            val left = limit - category.spentMinor
            Text(
                if (left < 0) "${settings.format(-left)} over the limit of ${settings.format(limit)}"
                else "${settings.format(left)} left of ${settings.format(limit)}",
                color = if (left < 0) late else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.figures,
            )
        } else if (hasName) {
            Text("Set a limit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun LimitBar(spentMinor: Long, limitMinor: Long, color: Color, track: Color) {
    val shape = RoundedCornerShape(4.dp)
    Box(Modifier.fillMaxWidth().height(8.dp).background(track, shape)) {
        if (spentMinor > 0) {
            val share = (spentMinor.toFloat() / limitMinor).coerceIn(0.01f, 1f)
            Box(Modifier.fillMaxWidth(share).height(8.dp).background(color, shape))
        }
    }
}

@Composable
private fun LimitDialog(
    target: String, limits: Map<String, Long>, settings: Settings,
    onDismiss: () -> Unit, onSave: (category: String, amountMinor: Long?) -> Unit,
) {
    val isNew = target == NEW_CATEGORY
    val current = limits[target]
    var name by rememberSaveable { mutableStateOf(if (isNew) "" else target) }
    var amount by rememberSaveable { mutableStateOf(current?.let(Money::toInput).orEmpty()) }
    val parsed = Money.parse(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    isNew -> "Limit a category"
                    target == Spending.WHOLE_MONTH -> "Limit for the whole month"
                    else -> "Limit for $target"
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isNew) {
                    OutlinedTextField(
                        name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Category") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
                OutlinedTextField(
                    amount, { amount = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Most to spend each month") },
                    prefix = { if (settings.symbol.isNotEmpty()) Text(settings.symbol + " ") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton({ onSave(name.trim(), parsed) }, enabled = parsed != null && (!isNew || name.isNotBlank())) { Text("Save limit") }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton({ onSave(target, null) }) { Text("Remove") }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}
