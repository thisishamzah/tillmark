package com.tillmark.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.core.BookKind
import com.tillmark.core.Entry

private enum class Tab(val label: String, @DrawableRes val icon: Int, val action: String) {
    BOOKS("Books", R.drawable.ic_book, "New book"),
    LEDGER("Ledger", R.drawable.ic_people, "New person"),
    SPENDING("My spending", R.drawable.ic_wallet, "Add expense"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    model: AppViewModel, onOpen: (Long) -> Unit, onSpend: (Long) -> Unit, onEdit: (Entry) -> Unit,
    onOverview: () -> Unit, onSettings: () -> Unit,
) {
    val books by model.books.collectAsStateWithLifecycle()
    val entries by model.allEntries.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.BOOKS) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var spendingBook by rememberSaveable { mutableStateOf<Long?>(null) }
    val spendingBooks = books.orEmpty().filter { it.kind == BookKind.PERSONAL }
    val openSpendingBook = spendingBooks.firstOrNull { it.id == spendingBook } ?: spendingBooks.firstOrNull()

    val wantsLedger by model.wantsLedger.collectAsStateWithLifecycle()
    LaunchedEffect(wantsLedger) {
        if (wantsLedger) {
            tab = Tab.LEDGER
            model.wantsLedger.value = false
        }
    }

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
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { choice ->
                    NavigationBarItem(
                        selected = tab == choice, onClick = { tab = choice },
                        icon = { Icon(painterResource(choice.icon), null) }, label = { Text(choice.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    when {
                        tab != Tab.SPENDING -> adding = true
                        openSpendingBook != null -> onSpend(openSpendingBook.id)
                        else -> model.openSpending(onSpend)
                    }
                },
                icon = { Icon(painterResource(R.drawable.ic_plus), tab.action) },
                text = { Text(tab.action) },
                containerColor = LocalMoneyColors.current.marigold,
                contentColor = Color(0xFF34102F),
            )
        },
    ) { padding ->
        val all = books ?: return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.BOOKS -> BooksTab(all, settings, onOpen, onOverview)
                Tab.LEDGER -> LedgerTab(model, all, entries ?: return@Box, settings, onOpen)
                Tab.SPENDING -> SpendingTab(
                    model, openSpendingBook, spendingBooks, entries ?: return@Box, Owed.of(all), settings,
                    onChoose = { spendingBook = it }, onOpen = onOpen, onEdit = onEdit,
                )
            }
        }
    }

    if (adding) {
        val kind = if (tab == Tab.LEDGER) BookKind.PERSON else BookKind.BUSINESS
        BookDialog(tab.action, "", kind, "Add", onDismiss = { adding = false }) { name, _ ->
            adding = false
            model.addBook(name, kind, onOpen)
        }
    }
}
