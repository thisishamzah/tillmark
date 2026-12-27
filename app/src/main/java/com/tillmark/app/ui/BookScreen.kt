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
import com.tillmark.app.data.BookEntity
import com.tillmark.app.data.Settings
import com.tillmark.app.export.ReportKind
import com.tillmark.core.Entry
import com.tillmark.core.EntryFilter
import com.tillmark.core.Ledger
import com.tillmark.core.LedgerDay
import com.tillmark.core.LedgerLine
import com.tillmark.core.Period
import com.tillmark.core.Slice
import com.tillmark.core.Totals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookScreen(
    model: AppViewModel, bookId: Long, onBack: () -> Unit, onAdd: (Boolean) -> Unit, onEdit: (Entry) -> Unit,
) {
    val bookFlow = remember(bookId) { model.book(bookId) }
    val entryFlow = remember(bookId) { model.entries(bookId) }
    val book by bookFlow.collectAsStateWithLifecycle(null)
    val entries by entryFlow.collectAsStateWithLifecycle(null)
    val settings by model.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var filter by remember { mutableStateOf(EntryFilter()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showSummary by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val today = LocalDate.now()
    val all = entries.orEmpty()
    val lines = remember(entries, filter, today) { Ledger.lines(all, filter, today) }
    val days = remember(lines) { Ledger.days(lines) }
    val totals = remember(lines) { Ledger.totals(lines.map { it.entry }) }

    fun share(kind: ReportKind) {
        val name = book?.name ?: return
        model.share(kind, name, describe(filter), lines) { context.startActivity(it) }
    }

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
                        canShare = lines.isNotEmpty(),
                        onShare = ::share,
                        onEdit = { editing = true },
                        onDelete = { deleting = true },
                    )
                },
                colors = bandBarColors(),
            )
        },
        bottomBar = { MoneyButtons(onAdd) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { BalanceBand(totals, book, filter.isActive, settings) }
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
                item { Filters(all, filter) { filter = it } }
                item {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!showSummary, { showSummary = false }, { Text("Entries") })
                        FilterChip(
                            showSummary, { showSummary = true }, { Text("Summary") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_chart), null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            when {
                entries == null -> Unit
                all.isEmpty() -> item {
                    EmptyNote("Nothing recorded yet", "Tap Cash in when money arrives and Cash out when it leaves.")
                }
                lines.isEmpty() -> item {
                    EmptyNote("No entries match", "Change or clear the filters to see more.")
                    TextButton({ filter = EntryFilter() }, Modifier.fillMaxWidth()) { Text("Clear filters") }
                }
                showSummary -> item { Summary(lines.map { it.entry }, settings) }
                else -> days.forEach { day ->
                    item(key = "day-${day.date}") { DayHeading(day, today, settings) }
                    items(day.lines, key = { it.entry.id }) { line -> EntryRow(line, settings) { onEdit(line.entry) } }
                }
            }
        }
    }

    val current = book
    if (editing && current != null) {
        BookDialog("Edit book", current.name, current.isPerson, "Save", { editing = false }) { name, isPerson ->
            editing = false
            model.editBook(bookId, name, isPerson)
        }
    }
    if (deleting && current != null) {
        ConfirmDialog(
            "Delete ${current.name}?",
            "Its ${all.size} entries and receipt photos are deleted for good. Save a backup first if you may need them.",
            "Delete book",
            onConfirm = {
                onBack()
                model.deleteBook(bookId)
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun BookMenu(canShare: Boolean, onShare: (ReportKind) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarIcon(R.drawable.ic_more, "More") { open = true }
        DropdownMenu(open, { open = false }) {
            @Composable
            fun option(text: String, enabled: Boolean = true, onClick: () -> Unit) =
                DropdownMenuItem({ Text(text) }, { open = false; onClick() }, enabled = enabled)
            option("Share as PDF", canShare) { onShare(ReportKind.PDF) }
            option("Share as Excel", canShare) { onShare(ReportKind.EXCEL) }
            option("Edit book") { onEdit() }
            option("Delete book") { onDelete() }
        }
    }
}

@Composable
private fun BalanceBand(totals: Totals, book: BookEntity?, isFiltered: Boolean, settings: Settings) {
    val colors = LocalMoneyColors.current
    val isDebt = book?.isPerson == true && !isFiltered
    Column(Modifier.fillMaxWidth().background(colors.band).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Text(
            when {
                isDebt -> debtLabel(totals.netMinor)
                isFiltered -> "Net of the entries shown"
                else -> "Balance"
            },
            color = colors.onBand.copy(alpha = 0.8f),
        )
        Text(
            settings.format(if (isDebt) abs(totals.netMinor) else totals.netMinor),
            color = colors.onBand, style = MaterialTheme.typography.displaySmall.figures,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            BandFigure("Cash in", settings.format(totals.inMinor))
            BandFigure("Cash out", settings.format(totals.outMinor))
        }
    }
}

@Composable
private fun MoneyButtons(onAdd: (Boolean) -> Unit) {
    val colors = LocalMoneyColors.current
    Surface(shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listOf(
                Triple("Cash in", R.drawable.ic_plus, colors.inButton),
                Triple("Cash out", R.drawable.ic_minus, colors.outButton),
            ).forEachIndexed { index, (label, icon, color) ->
                Button(
                    { onAdd(index == 0) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(12.dp),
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
private fun Filters(entries: List<Entry>, filter: EntryFilter, onChange: (EntryFilter) -> Unit) {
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
            label = when (filter.isIn) { null -> "In and out"; true -> "Cash in"; false -> "Cash out" },
            isOn = filter.isIn != null,
            options = listOf("In and out" to null, "Cash in" to true, "Cash out" to false)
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
private fun Picker(label: String, isOn: Boolean, options: List<Pair<String, () -> Unit>>) {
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

private fun describe(filter: EntryFilter): String = listOfNotNull(
    filter.customRange?.let { "${it.start} to ${it.endInclusive}" } ?: filter.period.label,
    filter.isIn?.let { if (it) "Cash in" else "Cash out" },
    filter.party, filter.category, filter.mode,
    filter.query.trim().takeIf { it.isNotEmpty() }?.let { "Matching \"$it\"" },
).joinToString(", ")

@Composable
private fun DayHeading(day: LedgerDay, today: LocalDate, settings: Settings) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(day.date.readable(today), style = MaterialTheme.typography.titleMedium)
        Text(
            settings.format(day.totals.netMinor), style = MaterialTheme.typography.bodyMedium.figures,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(line: LedgerLine, settings: Settings, onClick: () -> Unit) {
    val entry = line.entry
    val colors = LocalMoneyColors.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val title = entry.party.ifBlank { entry.remark }.ifBlank { entry.category }.ifBlank { if (entry.isIn) "Cash in" else "Cash out" }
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
                if (entry.receipt != null) {
                    Icon(painterResource(R.drawable.ic_receipt), "Has a receipt", Modifier.padding(start = 6.dp).size(16.dp), quiet)
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (entry.isIn) "+" else "-") + settings.format(entry.amountMinor),
                color = if (entry.isIn) colors.cashIn else colors.cashOut,
                style = MaterialTheme.typography.titleMedium.figures,
            )
            Text(settings.format(line.balanceMinor), color = quiet, style = MaterialTheme.typography.bodySmall.figures)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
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
private fun Bars(title: String, slices: List<Slice>, settings: Settings, color: Color, amount: (Totals) -> Long) {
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
