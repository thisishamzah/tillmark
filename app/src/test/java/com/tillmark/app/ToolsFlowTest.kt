package com.tillmark.app

import android.app.KeyguardManager
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import com.tillmark.app.data.Settings
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.Every
import com.tillmark.core.Grouping
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

class LockFlowTest : AppFlow() {
    private fun leaveFor(time: Duration) {
        screen.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.advanceBy(time)
        screen.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    @Test
    fun lockingKeepsAHalfTypedEntry() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.settings.update(app.settings.settings.value.copy(locks = true))
        waitFor("Start your first book")
        addBook("Shop")
        tap("Cash out")
        waitFor("New entry")
        listOf("4", "2").forEach(::tap)
        leaveFor(Duration.ofSeconds(10))
        waitFor("New entry")
        leaveFor(Duration.ofMinutes(2))
        waitFor("Tillmark is locked")
        assertEquals(0, screen.onAllNodesWithText("New entry").fetchSemanticsNodes().size)
        screen.runOnUiThread { app.lock.unlock() }
        waitFor("New entry")
        waitFor("42")
    }
}

class MatchFlowTest : AppFlow() {
    @Test
    fun aPaymentCanClearANewerInvoice() {
        val maya = runBlocking {
            app.repository.addBook("Maya", BookKind.PERSON).also { book ->
                app.repository.save(Entry(0, book, false, 10_000, LocalDate.now().minusDays(9), 600, remark = "Old order"))
                app.repository.save(Entry(0, book, false, 6_000, LocalDate.now().minusDays(2), 600, remark = "Cakes"))
            }
        }
        waitFor("Start your first book")
        tap("Ledger")
        waitFor("Maya")
        tap("Maya")
        waitFor("You got")
        screen.onNode(hasText("You got") and hasClickAction()).performClick()
        waitFor("Pays the oldest first")
        tap("Done")
        screen.onNodeWithText("Pays the oldest first").performScrollTo().performClick()
        screen.onNode(hasText("Cakes", substring = true)).performClick()
        waitFor("60")
        tap("Save")
        waitFor("You got")
        val entries = runBlocking { app.repository.entries(maya).first() }
        val payment = entries.single { it.isIn }
        assertEquals(6_000L, payment.amountMinor)
        assertEquals(entries.single { it.remark == "Cakes" }.id, payment.settlesId)
    }
}

class RepeatFlowTest : AppFlow() {
    @Test
    fun anEntryIsMadeToRepeatThenChangedAndStopped() {
        waitFor("Start your first book")
        addBook("Shop")
        tap("Cash out")
        waitFor("New entry")
        listOf("9", "0").forEach(::tap)
        tap("Done")
        screen.onNodeWithText("Does not repeat").performScrollTo().performClick()
        tap("Every month")
        tap("Save")
        waitFor("Balance")
        assertEquals(1, entriesOf("Shop").size)
        fun stored() = runBlocking { app.repository.repeats.first() }
        assertEquals(LocalDate.now().plusMonths(1), stored().single().next)
        assertEquals(Every.MONTH, stored().single().every)

        tapIcon("More")
        tap("Repeating entries")
        waitFor("Shop")
        tap("Shop")
        waitFor("Amount from now on")
        type("Amount from now on", "5")
        tap("Save")
        screen.waitUntil(10_000) { stored().single().entry.amountMinor != 9_000L }
        tap("Shop")
        tap("Stop repeating")
        waitFor("Nothing repeats yet")
        tap("Undo")
        waitFor("Shop")
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h2300dp-xhdpi")
class SettingsPictureTest : Screenshots("light") {
    @Test
    fun settings() {
        shadowOf(screen.activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        tapSettings()
        waitFor("Choose where to keep it")
        capture("settings-new")
    }

    private fun tapSettings() {
        screen.onNode(hasContentDescription("Settings")).performClick()
    }
}

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ToolPicturesTest : Screenshots("light") {
    @Test
    fun repeatsAndMatches() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        val today = LocalDate.now()
        runBlocking {
            val shop = app.repository.addBook("Corner shop")
            app.repository.saveRepeating(Entry(0, shop, false, 90_000, today, 540, remark = "Shop rent", category = "Rent"), Every.MONTH, today)
            app.repository.saveRepeating(Entry(0, shop, false, 36_000, today, 540, "Sam", category = "Wages"), Every.WEEK, today)
            val maya = app.repository.addBook("Maya Catering", BookKind.PERSON)
            app.repository.save(Entry(0, maya, false, 45_000, today.minusDays(20), 600, remark = "Bulk order", due = today.plusDays(4)))
            app.repository.save(Entry(0, maya, false, 18_000, today.minusDays(5), 600, remark = "Cakes", due = today.plusDays(9)))
            val cakes = app.repository.entries(maya).first().first { it.remark == "Cakes" }
            app.repository.save(Entry(0, maya, true, 18_000, today, 660, remark = "Bank transfer", settlesId = cakes.id))
        }
        screen.onNodeWithText("Ledger").performClick()
        waitFor("Maya Catering")
        capture("alerts-card")
        screen.onNodeWithText("Maya Catering").performClick()
        waitFor("Pays Cakes")
        capture("match")
        screen.onNodeWithText("Bank transfer").performClick()
        waitFor("Edit entry")
        capture("match-entry")
        screen.onNode(hasContentDescription("Close")).performClick()
        waitFor("Pays Cakes")
        screen.onNode(hasContentDescription("More")).performClick()
        screen.onNodeWithText("Repeating entries").performClick()
        waitFor("Shop rent")
        capture("repeats")
    }
}
