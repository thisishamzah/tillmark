package com.tillmark.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import com.tillmark.core.MonthTotals
import com.tillmark.core.Overview
import com.tillmark.core.Period
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private const val BUSINESS_BOOKS = 0L
private const val ALL_BOOKS = -1L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(model: AppViewModel, onBack: () -> Unit) {
    val books by model.books.collectAsStateWithLifecycle()
    val entries by model.allEntries.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(Period.THIS_MONTH) }
    var scope by rememberSaveable { mutableStateOf(BUSINESS_BOOKS) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Overview") },
                navigationIcon = { BarIcon(R.drawable.ic_back, "Back", onBack) },
                colors = bandBarColors(),
            )
        },
    ) { padding ->
        val allBooks = books ?: return@Scaffold
        val all = entries ?: return@Scaffold
        val today = LocalDate.now()
        val overview = remember(allBooks, all, period, scope, today) {
            val names = allBooks.associate { it.id to it.name }
            val included = when (scope) {
                BUSINESS_BOOKS -> allBooks.filter { it.kind == BookKind.BUSINESS }.map { it.id }.toSet()
                ALL_BOOKS -> names.keys
                else -> setOf(scope)
            }
            Overview.of(all.filter { it.bookId in included }, period, today) { names[it].orEmpty() }
        }
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())) {
            Headline(overview, period, allBooks.firstOrNull { it.id == scope }?.kind ?: BookKind.BUSINESS, Owed.of(allBooks), settings)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Picker(period.label, true, Period.entries.map { it.label to { period = it } })
                val scopes = listOf("Business books" to BUSINESS_BOOKS, "All books" to ALL_BOOKS) + allBooks.map { it.name to it.id }
                Picker(scopes.firstOrNull { it.second == scope }?.first ?: "Business books", true, scopes.map { (name, id) -> name to { scope = id } })
            }
            Column(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                if (overview.totals.count == 0) {
                    EmptyNote("Nothing in this period", "Choose a longer period or another book.")
                } else {
                    Findings(overview, period, settings)
                }
                Months(overview.months, settings)
                val money = LocalMoneyColors.current
                Bars("Where money went", overview.spending, settings, money.cashOut) { it.outMinor }
                Bars("Where money came from", overview.income, settings, money.cashIn) { it.inMinor }
                Bars("Most paid to", overview.paidTo.take(5), settings, money.cashOut) { it.outMinor }
                Bars("Most received from", overview.receivedFrom.take(5), settings, money.cashIn) { it.inMinor }
                if (overview.books.size > 1) {
                    Bars("Money moved by book", overview.books, settings, MaterialTheme.colorScheme.primary) { it.inMinor + it.outMinor }
                }
            }
        }
    }
}

@Composable
private fun Headline(overview: Overview, period: Period, kind: BookKind, owed: Owed, settings: Settings) {
    val colors = LocalMoneyColors.current
    Column(Modifier.fillMaxWidth().background(colors.band).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Text("Net, ${period.label.lowercase()}", color = colors.onBand.copy(alpha = 0.8f))
        Text(
            settings.format(overview.totals.netMinor), color = colors.onBand,
            style = MaterialTheme.typography.displaySmall.figures, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            BandFigure(kind.inLabel, settings.format(overview.totals.inMinor))
            BandFigure(kind.outLabel, settings.format(overview.totals.outMinor))
        }
        OwedRow(owed, settings)
    }
}

/** Plain sentences worked out from the entries. */
@Composable
private fun Findings(overview: Overview, period: Period, settings: Settings) {
    val totals = overview.totals
    val sentences = buildList {
        overview.previous?.let { before ->
            val against = if (period == Period.THIS_MONTH || period == Period.THIS_YEAR) {
                "than the same days ${if (period == Period.THIS_MONTH) "last month" else "last year"}"
            } else {
                "than the period before"
            }
            change("Cash in", totals.inMinor, before.inMinor, against)?.let(::add)
            change("Cash out", totals.outMinor, before.outMinor, against)?.let(::add)
        }
        overview.spending.firstOrNull()?.takeIf { overview.spending.size > 1 }?.let {
            add("${it.name} is the biggest cost, at ${it.totals.outMinor * 100 / totals.outMinor}% of cash out.")
        }
        overview.biggestExpense?.let {
            val what = it.party.ifBlank { it.remark }.ifBlank { it.category }
            add("Largest single payment: ${settings.format(it.amountMinor)}${if (what.isBlank()) "" else " for $what"}, ${it.date.readable()}.")
        }
        if (totals.outMinor > 0 && period != Period.TODAY && period != Period.YESTERDAY) {
            add("Average cash out per day: ${settings.format(overview.spentPerDayMinor)}.")
        }
    }
    if (sentences.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sentences.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

private fun change(label: String, now: Long, before: Long, against: String): String? {
    val percent = Overview.changePercent(now, before) ?: return null
    return if (percent == 0) "$label is about the same as before." else
        "$label is ${abs(percent)}% ${if (percent > 0) "higher" else "lower"} $against."
}

private val shortMonth = DateTimeFormatter.ofPattern("MMM")
private val longMonth = DateTimeFormatter.ofPattern("MMMM yyyy")

@Composable
fun Months(months: List<MonthTotals>, settings: Settings) {
    val colors = LocalMoneyColors.current
    var selected by rememberSaveable { mutableIntStateOf(months.lastIndex) }
    val largest = months.maxOf { maxOf(it.totals.inMinor, it.totals.outMinor) }
    if (largest == 0L) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Last ${months.size} months", style = MaterialTheme.typography.titleLarge)
        val shown = months[selected]
        Text(shown.month.format(longMonth), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Key("In ${settings.format(shown.totals.inMinor)}", colors.cashIn)
            Key("Out ${settings.format(shown.totals.outMinor)}", colors.cashOut)
        }
        Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            months.forEachIndexed { index, month ->
                val isSelected = index == selected
                val spoken = "${month.month.format(longMonth)}, in ${settings.format(month.totals.inMinor)}, out ${settings.format(month.totals.outMinor)}"
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { selected = index }.semantics(mergeDescendants = true) { contentDescription = spoken }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.weight(1f), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
                        MonthBar(month.totals.inMinor, largest, colors.cashIn)
                        MonthBar(month.totals.outMinor, largest, colors.cashOut)
                    }
                    Text(
                        month.month.format(shortMonth), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthBar(amount: Long, largest: Long, color: Color) {
    if (amount == 0L) return
    val share = (amount.toFloat() / largest).coerceIn(0.015f, 1f)
    Box(Modifier.width(14.dp).fillMaxHeight(share).background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
}

@Composable
private fun Key(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Text(text, style = MaterialTheme.typography.bodyMedium.figures)
    }
}
