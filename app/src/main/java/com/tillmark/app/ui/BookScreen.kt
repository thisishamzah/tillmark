package com.tillmark.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Settings
import com.tillmark.app.export.Report
import com.tillmark.app.export.Reports
import com.tillmark.core.BookKind
import com.tillmark.core.Debt
import com.tillmark.core.Debts
import com.tillmark.core.Entry
import com.tillmark.core.EntryFilter
import com.tillmark.core.Ledger
import com.tillmark.core.LedgerDay
import com.tillmark.core.LedgerLine
import com.tillmark.core.Period
import com.tillmark.core.ReportWords
import com.tillmark.core.Slice
import com.tillmark.core.Totals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

private enum class BookView { ENTRIES, UNPAID, SUMMARY }

private val BookKind.noun get() = if (this == BookKind.PERSON) "person" else "book"

/** True is money in. A person's book and your own spending mostly record money going out, so that comes first. */
private val BookKind.directions get() = if (this == BookKind.BUSINESS) listOf(true, false) else listOf(false, true)

private fun firstStep(kind: BookKind) = when (kind) {
    BookKind.BUSINESS -> "Tap Cash in when money arrives and Cash out when it leaves."
    BookKind.PERSON -> "Tap You gave for goods or money they have to pay back, and You got when they pay."
    BookKind.PERSONAL -> "Tap Spent each time you pay for something of your own."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookScreen(
    model: AppViewModel, bookId: Long, onBack: () -> Unit, onAdd: (Boolean) -> Unit, onEdit: (Entry) -> Unit,
    onRepeats: () -> Unit, onSettle: (Long) -> Unit,
) {
    val bookFlow = remember(bookId) { model.book(bookId) }
    val entryFlow = remember(bookId) { model.entries(bookId) }
    val book by bookFlow.collectAsStateWithLifecycle(null)
    val entries by entryFlow.collectAsStateWithLifecycle(null)
    val settings by model.settings.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf(EntryFilter()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var view by rememberSaveable { mutableStateOf(BookView.ENTRIES) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var exporting by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val today = LocalDate.now()
    val all = entries.orEmpty()
    val kind = book?.kind ?: BookKind.BUSINESS
    val debt = remember(entries, kind, today) { if (kind == BookKind.PERSON) Debts.of(all, today) else null }
    val byId = remember(entries) { all.associateBy { it.id } }
    val matching = remember(entries, filter, today) { Ledger.lines(all, filter, today) }
    val lines = if (view == BookView.UNPAID && debt != null) {
        matching.filter { (debt.unpaid[it.entry.id] ?: 0) > 0 }
    } else {
        matching
    }
    val days = remember(lines) { Ledger.days(lines) }
    val totals = remember(lines) { Ledger.totals(lines.map { it.entry }) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(book?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BarIcon(R.drawable.ic_back, "Back", onBack) },
                actions = {
                    BarIcon(R.drawable.ic_search, if (searching) "Close search" else "Search") {
                        searching = !searching
                        if (!searching) filter = filter.copy(query = "")
                    }
                    BookMenu(
                        kind,
                        canExport = matching.isNotEmpty(),
                        onExport = { exporting = true },
                        onRepeats = onRepeats,
                        onEdit = { editing = true },
                        onDelete = { deleting = true },
                    )
                },
                colors = bandBarColors(),
            )
        },
        bottomBar = { if (book != null) MoneyButtons(kind, onAdd) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { BalanceBand(totals, kind, debt.takeUnless { filter.isActive }, filter.isActive, settings) }
            if (debt != null && debt.balanceMinor != 0L) {
                item { DebtActions(book?.name.orEmpty(), debt, settings, onSettle) }
            }
            if (searching) {
                item {
                    OutlinedTextField(
                        filter.query, { filter = filter.copy(query = it) },
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        placeholder = { Text("Name, note or amount") }, singleLine = true,
                    )
                }
            }
            if (all.isNotEmpty()) {
                item { Filters(all, kind, filter) { filter = it } }
                item {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(view == BookView.ENTRIES, { view = BookView.ENTRIES }, { Text("Entries") })
                        if (debt != null) {
                            FilterChip(view == BookView.UNPAID, { view = BookView.UNPAID }, { Text("Unpaid") })
                        }
                        FilterChip(
                            view == BookView.SUMMARY, { view = BookView.SUMMARY }, { Text("Summary") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_chart), null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            when {
                entries == null -> Unit
                all.isEmpty() -> item {
                    EmptyNote("Nothing recorded yet", firstStep(kind))
                }
                lines.isEmpty() && matching.isNotEmpty() -> item {
                    EmptyNote("Nothing unpaid", "Everything here has been paid off.")
                }
                lines.isEmpty() -> item {
                    EmptyNote("No entries match", "Change or clear the filters to see more.")
                    TextButton({ filter = EntryFilter() }, Modifier.fillMaxWidth()) { Text("Clear filters") }
                }
                view == BookView.SUMMARY -> item { Summary(lines.map { it.entry }, settings) }
                else -> days.forEach { day ->
                    item(key = "day-${day.date}") { DayHeading(day, today, settings, showsNet = debt == null) }
                    items(day.lines, key = { it.entry.id }) { line ->
                        val pays = if (debt == null) null else byId[line.entry.settlesId]?.takeIf { it.isIn != line.entry.isIn }
                        EntryRow(line, kind, settings, debt, today, pays) { onEdit(line.entry) }
                    }
                }
            }
        }
    }

    val current = book
    if (editing && current != null) {
        BookDialog("Edit ${kind.noun}", current.name, current.kind, "Save", canChangeKind = true, onDismiss = { editing = false }) { name, newKind ->
            editing = false
            model.editBook(bookId, name, newKind)
        }
    }
    if (exporting && current != null) {
        // The debt at the end of the chosen dates, whatever else is filtered out.
        val upToDate = Ledger.lines(all, EntryFilter(period = filter.period, customRange = filter.customRange), today)
        val report = Report(current.name, describe(filter, kind), matching, kind, upToDate.firstOrNull()?.balanceMinor ?: 0)
        ExportDialog(model, report) { exporting = false }
    }
    if (deleting && current != null) {
        ConfirmDialog(
            "Delete ${current.name}?",
            "Its ${all.size} entries and attached files are deleted for good. Save a backup first if you may need them.",
            "Delete ${kind.noun}",
            onConfirm = {
                onBack()
                model.deleteBook(bookId)
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun BookMenu(kind: BookKind, canExport: Boolean, onExport: () -> Unit, onRepeats: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarIcon(R.drawable.ic_more, "More") { open = true }
        DropdownMenu(open, { open = false }) {
            @Composable
            fun option(text: String, enabled: Boolean = true, onClick: () -> Unit) =
                DropdownMenuItem({ Text(text) }, { open = false; onClick() }, enabled = enabled)
            option(if (kind == BookKind.PERSON) "Share statement" else "Export or share", canExport) { onExport() }
            option("Repeating entries") { onRepeats() }
            option("Edit ${kind.noun}") { onEdit() }
            option("Delete ${kind.noun}") { onDelete() }
        }
    }
}

@Composable
private fun BalanceBand(totals: Totals, kind: BookKind, debt: Debt?, isFiltered: Boolean, settings: Settings) {
    val colors = LocalMoneyColors.current
    Column(Modifier.fillMaxWidth().background(colors.band).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Text(
            when {
                debt != null -> debtLabel(debt.balanceMinor)
                isFiltered -> "Net of the entries shown"
                kind == BookKind.PERSONAL -> "Money in less what you spent"
                else -> "Balance"
            },
            color = colors.onBand.copy(alpha = 0.8f),
        )
        Text(
            settings.format(if (debt != null) abs(debt.balanceMinor) else totals.netMinor),
            color = colors.onBand, style = MaterialTheme.typography.displaySmall.figures,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            kind.directions.forEach { isIn ->
                BandFigure(if (isIn) kind.inLabel else kind.outLabel, settings.format(if (isIn) totals.inMinor else totals.outMinor))
            }
        }
    }
}

@Composable
private fun MoneyButtons(kind: BookKind, onAdd: (Boolean) -> Unit) {
    val colors = LocalMoneyColors.current
    Surface(shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            kind.directions.forEach { isIn ->
                val label = if (isIn) kind.inLabel else kind.outLabel
                val icon = if (isIn) R.drawable.ic_plus else R.drawable.ic_minus
                val color = if (isIn) colors.inButton else colors.outButton
                Button(
                    { onAdd(isIn) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(color, Color.White),
                ) {
                    Icon(painterResource(icon), null, Modifier.size(20.dp))
                    Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Filters(entries: List<Entry>, kind: BookKind, filter: EntryFilter, onChange: (EntryFilter) -> Unit) {
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    fun names(key: (Entry) -> String) = entries.map(key).filter { it.isNotBlank() }.distinct().sorted()

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val range = filter.customRange
        Picker(
            label = if (range != null) "${range.start.readable()} to ${range.endInclusive.readable()}" else filter.period.label,
            isOn = range != null || filter.period != Period.ALL,
            options = Period.entries.map { period ->
                period.label to { onChange(filter.copy(period = period, customRange = null)) }
            } + ("Choose dates" to { pickingDates = true }),
        )
        Picker(
            label = when (filter.isIn) { null -> "In and out"; true -> kind.inLabel; false -> kind.outLabel },
            isOn = filter.isIn != null,
            options = listOf("In and out" to null, kind.inLabel to true, kind.outLabel to false)
                .map { (text, value) -> text to { onChange(filter.copy(isIn = value)) } },
        )
        NamePicker("Any party", names { it.party }, filter.party) { onChange(filter.copy(party = it)) }
        NamePicker("Any category", names { it.category }, filter.category) { onChange(filter.copy(category = it)) }
        NamePicker("Any payment mode", names { it.mode }, filter.mode) { onChange(filter.copy(mode = it)) }
    }

    if (pickingDates) {
        RangeDialog(onDismiss = { pickingDates = false }) {
            pickingDates = false
            onChange(filter.copy(period = Period.ALL, customRange = it))
        }
    }
}

@Composable
private fun NamePicker(any: String, names: List<String>, selected: String?, onPick: (String?) -> Unit) {
    if (names.isEmpty()) return
    Picker(
        selected ?: any, selected != null,
        listOf(any to { onPick(null) }) + names.map { name -> name to { onPick(name) } },
    )
}

@Composable
fun Picker(label: String, isOn: Boolean, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(isOn, { open = true }, { Text(label, maxLines = 1) })
        DropdownMenu(open, { open = false }) {
            options.forEach { (text, pick) -> DropdownMenuItem({ Text(text) }, { open = false; pick() }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeDialog(onDismiss: () -> Unit, onPick: (ClosedRange<LocalDate>) -> Unit) {
    val state = rememberDateRangePickerState()
    val start = state.selectedStartDateMillis
    val end = state.selectedEndDateMillis ?: start
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ onPick(start!!.toUtcDate()..end!!.toUtcDate()) }, enabled = start != null) { Text("Show") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state, Modifier.weight(1f))
    }
}

/** The Material pickers report the chosen day as midnight UTC, whatever the phone's time zone. */
fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun describe(filter: EntryFilter, kind: BookKind): String = listOfNotNull(
    filter.customRange?.let { "${it.start} to ${it.endInclusive}" } ?: filter.period.label,
    filter.isIn?.let { isIn -> ReportWords(kind).let { if (isIn) it.inLabel else it.outLabel } },
    filter.party, filter.category, filter.mode,
    filter.query.trim().takeIf { it.isNotEmpty() }?.let { "Matching \"$it\"" },
).joinToString(", ")

@Composable
private fun DayHeading(day: LedgerDay, today: LocalDate, settings: Settings, showsNet: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(day.date.readable(today), style = MaterialTheme.typography.titleMedium)
        if (showsNet) Text(
            settings.format(day.totals.netMinor), style = MaterialTheme.typography.bodyMedium.figures,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun EntryRow(line: LedgerLine, kind: BookKind, settings: Settings, debt: Debt?, today: LocalDate, pays: Entry? = null, onClick: () -> Unit) {
    val entry = line.entry
    val colors = LocalMoneyColors.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    // In a person's book every entry is about that person, so what it was for says more.
    val names = if (debt != null) listOf(entry.remark, entry.category) else listOf(entry.party, entry.remark, entry.category)
    val title = names.firstOrNull { it.isNotBlank() } ?: if (entry.isIn) kind.inLabel else kind.outLabel
    val details = listOf(readableTime(entry.minuteOfDay), entry.remark, entry.category, entry.mode)
        .filter { it.isNotBlank() && it != title }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    details, Modifier.weight(1f, fill = false), quiet, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (entry.attachments.isNotEmpty()) {
                    Icon(painterResource(R.drawable.ic_receipt), "Has attachments", Modifier.padding(start = 6.dp).size(16.dp), quiet)
                }
            }
            if (pays != null) {
                Text(
                    "Pays ${debtTitle(pays, kind)}", color = quiet, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            debt?.unpaid?.get(entry.id)?.let { left -> PaidStatus(entry, left, settings, today) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (debt != null) settings.format(entry.amountMinor) else (if (entry.isIn) "+" else "-") + settings.format(entry.amountMinor),
                color = if (entry.isIn) colors.cashIn else colors.cashOut,
                style = MaterialTheme.typography.titleMedium.figures,
            )
            // Personal books track spending, not a balance, so a running total would only look like a debt.
            if (kind != BookKind.PERSONAL) Text(
                if (debt == null) settings.format(line.balanceMinor) else debtLabel(line.balanceMinor) +
                    if (line.balanceMinor == 0L) "" else " " + settings.format(abs(line.balanceMinor)),
                color = quiet, style = MaterialTheme.typography.bodySmall.figures,
            )
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** What one entry in a person's book is called. */
fun debtTitle(entry: Entry, kind: BookKind): String =
    entry.remark.ifBlank { entry.category }.ifBlank { if (entry.isIn) kind.inLabel else kind.outLabel }

/** Whether one debt was paid, in words as well as color. */
@Composable
private fun PaidStatus(entry: Entry, leftMinor: Long, settings: Settings, today: LocalDate) {
    val due = entry.due
    val isLate = leftMinor > 0 && due != null && due < today
    val status = when (leftMinor) {
        0L -> "Paid"
        entry.amountMinor -> "Unpaid"
        else -> "${settings.format(leftMinor)} unpaid"
    }
    val timing = if (leftMinor == 0L || due == null) "" else ", ${dueLabel(due, today)}"
    Text(
        status + timing, style = MaterialTheme.typography.labelLarge,
        color = when {
            leftMinor == 0L -> LocalMoneyColors.current.cashIn
            isLate -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
    )
}

@Composable
private fun DebtActions(name: String, debt: Debt, settings: Settings, onSettle: (Long) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (debt.overdueSince != null) {
            Text(
                "${settings.format(debt.overdueMinor)} overdue since ${debt.overdueSince!!.readable()}",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium.figures,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ onSettle(debt.balanceMinor) }) { Text("Settle up") }
            if (debt.owedToYouMinor > 0) {
                OutlinedButton({
                    val text = Debts.reminder(name, debt, settings::format) { it.readable() }
                    context.startActivity(Reports.shareText(text, "Send reminder"))
                }) { Text("Send reminder") }
            }
        }
    }
}

@Composable
private fun Summary(entries: List<Entry>, settings: Settings) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        val spending = Ledger.breakdown(entries.filterNot { it.isIn }, "No category") { it.category }
        val earning = Ledger.breakdown(entries.filter { it.isIn }, "No category") { it.category }
        Bars("Where money went", spending, settings, LocalMoneyColors.current.cashOut) { it.outMinor }
        Bars("Where money came from", earning, settings, LocalMoneyColors.current.cashIn) { it.inMinor }
        val modes = Ledger.breakdown(entries, "Not set") { it.mode }
        Bars("Moved by payment mode", modes, settings, MaterialTheme.colorScheme.primary) { it.inMinor + it.outMinor }
    }
}

@Composable
fun Bars(title: String, slices: List<Slice>, settings: Settings, color: Color, amount: (Totals) -> Long) {
    if (slices.isEmpty()) return
    val largest = slices.maxOf { amount(it.totals) }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        slices.forEach { slice ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(slice.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(settings.format(amount(slice.totals)), style = MaterialTheme.typography.bodyLarge.figures)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))) {
                    val share = (amount(slice.totals).toFloat() / largest).coerceIn(0.01f, 1f)
                    Box(Modifier.fillMaxWidth(share).height(8.dp).background(color, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}
