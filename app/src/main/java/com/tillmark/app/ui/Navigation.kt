package com.tillmark.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tillmark.app.AppViewModel
import kotlin.math.abs

@Composable
fun TillmarkNavigation(model: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.messages.collect { message ->
            val result = snackbar.showSnackbar(
                message.text, if (message.undo != null) "Undo" else null, duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
        }
    }
    val wantsLedger by model.wantsLedger.collectAsStateWithLifecycle()
    LaunchedEffect(wantsLedger) {
        // An entry that is being typed stays open. The ledger is shown once it is closed.
        if (wantsLedger && nav.currentDestination?.route?.startsWith("entry") != true) nav.popBackStack("books", inclusive = false)
    }
    val id = navArgument("id") { type = NavType.LongType }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = "books") {
            composable("books") {
                HomeScreen(
                    model,
                    onOpen = { nav.navigate("book/$it") },
                    onSpend = { nav.navigate("entry/$it/0/false") },
                    onEdit = { nav.navigate("entry/${it.bookId}/${it.id}/${it.isIn}") },
                    onOverview = { nav.navigate("overview") },
                    onSettings = { nav.navigate("settings") },
                )
            }
            composable("book/{id}", listOf(id)) { entry ->
                val bookId = entry.arguments!!.getLong("id")
                BookScreen(
                    model, bookId,
                    onBack = { nav.popBackStack("books", inclusive = false) },
                    onAdd = { isIn -> nav.navigate("entry/$bookId/0/$isIn") },
                    onEdit = { nav.navigate("entry/$bookId/${it.id}/${it.isIn}") },
                    onRepeats = { nav.navigate("repeats") },
                    onSettle = { balance -> nav.navigate("entry/$bookId/0/${balance < 0}?amount=${abs(balance)}") },
                )
            }
            composable(
                "entry/{id}/{entryId}/{isIn}?amount={amount}",
                listOf(
                    id,
                    navArgument("entryId") { type = NavType.LongType },
                    navArgument("isIn") { type = NavType.BoolType },
                    navArgument("amount") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) { entry ->
                val arguments = entry.arguments!!
                EntryScreen(
                    model,
                    bookId = arguments.getLong("id"),
                    entryId = arguments.getLong("entryId"),
                    startsAsIn = arguments.getBoolean("isIn"),
                    startAmountMinor = arguments.getLong("amount"),
                    onDone = {
                        // From the My spending tab there is no book screen to go back to.
                        if (!nav.popBackStack("book/{id}", inclusive = false)) nav.popBackStack("books", inclusive = false)
                    },
                )
            }
            composable("overview") {
                OverviewScreen(model, onBack = { nav.popBackStack("books", inclusive = false) })
            }
            composable("settings") {
                SettingsScreen(
                    model,
                    onCurrency = { nav.navigate("currency") },
                    onRepeats = { nav.navigate("repeats") },
                    onBack = { nav.popBackStack("books", inclusive = false) },
                )
            }
            composable("repeats") { RepeatsScreen(model, onBack = { nav.popBackStack("repeats", inclusive = true) }) }
            composable("currency") {
                CurrencyScreen(model, onBack = { nav.popBackStack("settings", inclusive = false) })
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
    }
}
