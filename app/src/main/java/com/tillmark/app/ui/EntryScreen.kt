package com.tillmark.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import com.tillmark.core.Attachment
import com.tillmark.core.BookKind
import com.tillmark.core.Calculator
import com.tillmark.core.Debts
import com.tillmark.core.Entry
import com.tillmark.core.Every
import com.tillmark.core.Money
import com.tillmark.core.Repeat
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.launch

private val starterModes = listOf("Cash", "Card", "Bank transfer")
private fun starterCategories(kind: BookKind) = when (kind) {
    BookKind.BUSINESS -> listOf("Sales", "Supplies", "Wages", "Rent", "Transport", "Food")
    BookKind.PERSON -> emptyList()
    BookKind.PERSONAL -> listOf("Groceries", "Rent", "Transport", "Eating out", "Bills", "Health", "School", "Clothes")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(model: AppViewModel, bookId: Long, entryId: Long, startsAsIn: Boolean, startAmountMinor: Long, onDone: () -> Unit) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val books by model.books.collectAsStateWithLifecycle()
    val parties by model.parties.collectAsStateWithLifecycle()
    val book = books?.firstOrNull { it.id == bookId }
    val kind = book?.kind ?: BookKind.BUSINESS
    val usedCategories by remember(kind) { model.categories(kind) }.collectAsStateWithLifecycle(emptyList())
    val usedModes by model.modes.collectAsStateWithLifecycle()

    var isIn by rememberSaveable { mutableStateOf(startsAsIn) }
    var amount by rememberSaveable { mutableStateOf(if (startAmountMinor > 0) Money.toInput(startAmountMinor) else "") }
    var party by rememberSaveable { mutableStateOf("") }
    var remark by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf("") }
    var attachments by rememberSaveable(stateSaver = AttachmentListSaver) { mutableStateOf(emptyList<Attachment>()) }
    val readings = remember { mutableStateMapOf<String, Reading>() }
    // The suggestion that was used or ignored. It comes back once another receipt changes it.
    var settledSuggestion by rememberSaveable { mutableStateOf<String?>(null) }
    // Null means "whenever it is saved", so a screen left open does not record a stale time.
    var epochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var minuteOfDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var dueEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var settlesId by rememberSaveable { mutableStateOf<Long?>(null) }
    var every by rememberSaveable { mutableStateOf<Every?>(null) }
    var alsoBookId by rememberSaveable { mutableStateOf<Long?>(null) }

    var isLoaded by rememberSaveable { mutableStateOf(entryId == 0L) }
    var isChanged by rememberSaveable { mutableStateOf(false) }
    var showAmountError by rememberSaveable { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<EntryDialog?>(null) }
    val amountFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var showKeypad by remember { mutableStateOf(false) }

    LaunchedEffect(entryId) {
        if (!isLoaded) {
            val stored = model.entry(entryId)
            if (stored == null) {
                onDone()
                return@LaunchedEffect
            }
            isIn = stored.isIn
            amount = Money.toInput(stored.amountMinor)
            party = stored.party
            remark = stored.remark
            category = stored.category
            mode = stored.mode
            attachments = stored.attachments
            epochDay = stored.date.toEpochDay()
            minuteOfDay = stored.minuteOfDay
            dueEpochDay = stored.due?.toEpochDay()
            settlesId = stored.settlesId
            isLoaded = true
        } else if (entryId == 0L && amount.isEmpty()) {
            amountFocus.requestFocus()
        }
    }

    fun draft(amountMinor: Long): Entry {
        val now = LocalTime.now()
        return Entry(
            entryId, bookId, isIn, amountMinor,
            epochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(),
            minuteOfDay ?: (now.hour * 60 + now.minute),
            party.trim(), remark.trim(), category.trim(), mode.trim(), attachments,
            dueEpochDay?.let(LocalDate::ofEpochDay), settlesId,
        )
    }

    fun save(addAnother: Boolean) {
        val minor = Money.parse(amount)
        if (minor == null) {
            showAmountError = true
            return
        }
        if (isSaving) return
        isSaving = true
        val entry = draft(minor)
        val copy = alsoBookId?.let { entry.copy(bookId = it, party = book?.name.orEmpty(), due = null, settlesId = null) }
        model.save(entry, copy, every) {
            isSaving = false
            if (addAnother) {
                amount = ""
                party = ""
                remark = ""
                dueEpochDay = null
                settlesId = null
                every = null
                attachments = emptyList()
                readings.clear()
                settledSuggestion = null
                isChanged = false
                amountFocus.requestFocus()
            } else {
                onDone()
            }
        }
    }

    fun leave() { if (isChanged) dialog = EntryDialog.DISCARD else onDone() }
    BackHandler { leave() }
    BackHandler(showKeypad) { focus.clearFocus() }

    val work = rememberCoroutineScope()
    fun read(attachment: Attachment) {
        readings[attachment.file] = Reading.Busy
        work.launch {
            readings[attachment.file] = model.readReceipt(attachment)
        }
    }

    val accent = LocalMoneyColors.current.let { if (isIn) it.inButton else it.outButton }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (entryId == 0L) "New entry" else "Edit entry") },
                navigationIcon = { BarIcon(R.drawable.ic_close, "Close", ::leave) },
                actions = { if (entryId != 0L && isLoaded) EntryMenu { dialog = it } },
                colors = bandBarColors(),
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showKeypad) {
                    Keypad(
                        onKey = {
                            amount = Calculator.press(amount, it)
                            isChanged = true
                            showAmountError = false
                        },
                        onDone = { focus.clearFocus() },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val shape = RoundedCornerShape(12.dp)
                    if (entryId == 0L) {
                        OutlinedButton({ save(addAnother = true) }, Modifier.weight(1f).height(52.dp), shape = shape) {
                            Text("Save, add another")
                        }
                    }
                    Button(
                        { save(addAnother = false) }, Modifier.weight(1f).height(52.dp), enabled = isLoaded, shape = shape,
                        colors = ButtonDefaults.buttonColors(accent, Color.White),
                    ) { Text("Save") }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(isIn, { isIn = true; isChanged = true }, { Text(kind.inLabel) })
                FilterChip(!isIn, { isIn = false; isChanged = true }, { Text(kind.outLabel) })
            }
            val parsed = Money.parse(amount)
            OutlinedTextField(
                amount, {},
                Modifier.fillMaxWidth().focusRequester(amountFocus).onFocusChanged { showKeypad = it.isFocused },
                // The calculator keypad types here, so the system keyboard stays away.
                readOnly = true,
                label = { Text("Amount") },
                prefix = { if (settings.symbol.isNotEmpty()) Text(settings.symbol + " ") },
                textStyle = MaterialTheme.typography.headlineMedium.figures,
                isError = showAmountError,
                supportingText = {
                    when {
                        showAmountError -> Text("Enter an amount above zero, such as 250 or 120+35")
                        Money.isSum(amount) && parsed != null -> Text("= ${settings.format(parsed)}")
                    }
                },
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ dialog = EntryDialog.DATE }) {
                    Text((epochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now()).readable())
                }
                OutlinedButton({ dialog = EntryDialog.TIME }) { Text(minuteOfDay?.let(::readableTime) ?: "Now") }
            }
            if (kind == BookKind.PERSON) {
                MatchPicker(model, bookId, entryId, isIn, settlesId, settings) { chosen, left ->
                    settlesId = chosen
                    if (left != null && amount.isEmpty()) amount = Money.toInput(left)
                    showAmountError = false
                    isChanged = true
                }
                val due = dueEpochDay?.let(LocalDate::ofEpochDay)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ dialog = EntryDialog.DUE }) {
                        Text(if (due == null) "Add due date" else dueLabel(due, LocalDate.now()).replaceFirstChar(Char::uppercase))
                    }
                    if (due != null) TextButton({ dueEpochDay = null; isChanged = true }) { Text("Remove due date") }
                }
            } else {
                val label = if (kind == BookKind.PERSONAL) "Paid to" else "Customer or supplier"
                SuggestingField(label, party, parties.filter { party.isNotBlank() && it.contains(party.trim(), true) }) {
                    party = it
                    isChanged = true
                }
            }
            OutlinedTextField(
                remark, { remark = it.take(300); isChanged = true }, Modifier.fillMaxWidth(), label = { Text("Note") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            SuggestingField("Category", category, (usedCategories + starterCategories(kind)).distinct()) {
                category = it
                isChanged = true
            }
            SuggestingField("Payment mode", mode, (usedModes + starterModes).distinct()) {
                mode = it
                isChanged = true
            }
            if (entryId == 0L) {
                Column {
                    Picker(
                        every?.label ?: "Does not repeat", every != null,
                        listOf("Does not repeat" to { every = null }) + Every.entries.map { it.label to { every = it; isChanged = true } },
                    )
                    every?.let { chosen ->
                        val next = Repeat.of(draft(1), chosen, LocalDate.now()).next
                        Text(
                            "Adds itself again on ${next.readable()}, without attached files. Change or stop it in Settings.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val cashBooks = books.orEmpty().filter { it.kind == BookKind.BUSINESS }
            if (kind == BookKind.PERSON && entryId == 0L && cashBooks.isNotEmpty()) {
                Column {
                    Picker(
                        cashBooks.firstOrNull { it.id == alsoBookId }?.let { "Also add to ${it.name}" } ?: "Also add to a cash book",
                        alsoBookId != null,
                        listOf("No cash book" to { alsoBookId = null }) + cashBooks.map { it.name to { alsoBookId = it.id } },
                    )
                    Text(
                        "Only for money that really changed hands. The two entries are separate once saved.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AttachmentSection(
                model, attachments, readings, settings.readsOnline,
                onAdd = {
                    attachments = attachments + it
                    isChanged = true
                    read(it)
                },
                onRead = ::read,
                onRemove = {
                    attachments = attachments - it
                    readings.remove(it.file)
                    isChanged = true
                },
            )
            val suggestion = ReceiptSuggestion.of(attachments, readings)
            if (suggestion != null && suggestion.toString() != settledSuggestion) {
                val date = suggestion.date.takeIf { epochDay == null }
                val shop = suggestion.shop.takeIf { party.isBlank() }
                SuggestionCard(
                    suggestion, date, shop, settings,
                    onFill = {
                        if (suggestion.amounts.isNotEmpty()) amount = suggestion.amountText
                        date?.let { epochDay = it.toEpochDay() }
                        shop?.let { party = it }
                        showAmountError = false
                        isChanged = true
                        settledSuggestion = suggestion.toString()
                    },
                    onDismiss = { settledSuggestion = suggestion.toString() },
                )
            }
        }
    }

    val close = { dialog = null }
    when (dialog) {
        EntryDialog.DATE -> DateDialog(epochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(), close) {
            epochDay = it.toEpochDay()
            isChanged = true
        }
        EntryDialog.DUE -> DateDialog(dueEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now().plusDays(30), close) {
            dueEpochDay = it.toEpochDay()
            isChanged = true
        }
        EntryDialog.TIME -> TimeDialog(
            minuteOfDay ?: LocalTime.now().let { it.hour * 60 + it.minute }, close,
        ) {
            minuteOfDay = it
            isChanged = true
        }
        EntryDialog.DISCARD -> ConfirmDialog("Discard this entry?", "What you typed is not saved.", "Discard", onDone, close)
        EntryDialog.DELETE -> ConfirmDialog(
            "Delete this entry?", "The book's balance will change.", "Delete",
            onConfirm = {
                model.deleteStored(entryId)
                onDone()
            },
            onDismiss = close,
        )
        EntryDialog.MOVE, EntryDialog.COPY -> {
            val isMove = dialog == EntryDialog.MOVE
            ChooseBookDialog(
                if (isMove) "Move to" else "Copy to", books.orEmpty().filter { it.id != bookId }, close,
            ) { target ->
                val minor = Money.parse(amount)
                if (minor == null) {
                    showAmountError = true
                } else {
                    if (isMove) model.move(draft(minor), target) else model.copy(draft(minor), target)
                    onDone()
                }
            }
        }
        null -> Unit
    }
}

/**
 * Which unpaid entry this one pays. Shown only when there is something to pay, or a choice made earlier.
 * [onPick] also gets what is still unpaid of the chosen entry.
 */
@Composable
private fun MatchPicker(
    model: AppViewModel, bookId: Long, entryId: Long, isIn: Boolean, chosen: Long?, settings: Settings,
    onPick: (Long?, Long?) -> Unit,
) {
    val entries by remember(bookId) { model.entries(bookId) }.collectAsStateWithLifecycle(emptyList())
    // Without this entry itself, so what it already pays can be chosen again.
    val others = entries.filter { it.id != entryId }
    val unpaid = remember(entries, entryId) { Debts.of(others, LocalDate.now()).unpaid }
    val open = others.filter { it.isIn != isIn && (unpaid[it.id] ?: 0) > 0 }.sortedBy { it.date }
    val current = others.firstOrNull { it.id == chosen && it.isIn != isIn }
    if (open.isEmpty() && current == null) return
    fun name(entry: Entry) = "${debtTitle(entry, BookKind.PERSON)}, ${entry.date.readable()}"
    Column {
        Picker(
            current?.let { "Pays ${name(it)}" } ?: "Pays the oldest first", current != null,
            listOf("Pays the oldest first" to { onPick(null, null) }) + open.map { entry ->
                val left = unpaid.getValue(entry.id)
                "${name(entry)}: ${settings.format(left)} unpaid" to { onPick(entry.id, left) }
            },
        )
        if (current != null) {
            Text(
                "Anything above that amount goes to the oldest unpaid entry.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private enum class EntryDialog { DATE, DUE, TIME, DISCARD, DELETE, MOVE, COPY }

@Composable
private fun EntryMenu(onChoose: (EntryDialog) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarIcon(R.drawable.ic_more, "More") { open = true }
        DropdownMenu(open, { open = false }) {
            listOf(
                "Move to another book" to EntryDialog.MOVE,
                "Copy to another book" to EntryDialog.COPY,
                "Delete entry" to EntryDialog.DELETE,
            ).forEach { (text, choice) -> DropdownMenuItem({ Text(text) }, { open = false; onChoose(choice) }) }
        }
    }
}

@Composable
private fun SuggestingField(label: String, value: String, suggestions: List<String>, onChange: (String) -> Unit) {
    Column {
        OutlinedTextField(
            value, { onChange(it.take(60)) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        val shown = suggestions.filter { it != value }.take(12)
        if (shown.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { name -> SuggestionChip({ onChange(name) }, { Text(name) }) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(start: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = start.toUtcMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(it.toUtcDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(startMinute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(startMinute / 60, startMinute % 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({
                onPick(state.hour * 60 + state.minute)
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChooseBookDialog(title: String, books: List<BookSummary>, onDismiss: () -> Unit, onPick: (BookSummary) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (books.isEmpty()) Text("There is no other book yet.")
                books.forEach { book ->
                    Text(
                        book.name,
                        Modifier.fillMaxWidth().clickable { onDismiss(); onPick(book) }.padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
