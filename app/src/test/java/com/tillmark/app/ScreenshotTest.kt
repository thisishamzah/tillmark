package com.tillmark.app

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.tillmark.app.data.Settings
import com.tillmark.core.Entry
import com.tillmark.core.Grouping
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class LightScreenshotTest : WalkThrough("light")

@Config(sdk = [35], qualifiers = "w400dp-h860dp-night-xhdpi")
class DarkScreenshotTest : WalkThrough("dark")

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ExportDialogTest : Screenshots("light") {
    /** Pretends WhatsApp is installed. The dialog is its own window, so it is pictured by itself. */
    @Test
    fun exportDialog() {
        val app = screen.activity.application as TillmarkApp
        val launcher = ComponentName("com.whatsapp", "com.whatsapp.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        runBlocking {
            val shop = app.repository.addBook("Corner shop", isPerson = false)
            app.repository.save(Entry(0, shop, true, 84_250, LocalDate.now(), 1090, "", "Till at closing"))
        }
        waitFor("Corner shop")
        screen.onNodeWithText("Corner shop").performClick()
        waitFor("Till at closing")
        screen.onNodeWithContentDescription("More").performClick()
        screen.onNodeWithText("Export or share").performClick()
        waitFor("Send on WhatsApp")
        capture("export", screen.onNode(isDialog()))
        screen.onNodeWithText("Text message").performClick()
        screen.onNodeWithText("Send on WhatsApp").performClick()
        screen.waitUntil(10_000) { screen.onAllNodesWithText("Send on WhatsApp").fetchSemanticsNodes().isEmpty() }
        val sent = shadowOf(app).nextStartedActivity
        assertEquals("com.whatsapp", sent.`package`)
        assertEquals(Intent.ACTION_SEND, sent.action)
    }
}

abstract class WalkThrough(folder: String) : Screenshots(folder) {
    @Test
    fun walkThrough() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        runBlocking {
            val shop = app.repository.addBook("Corner shop", isPerson = false)
            val person = app.repository.addBook("Maya Catering", isPerson = true)
            val today = LocalDate.now()
            listOf(
                Entry(0, shop, true, 84_250, today, 1090, "", "Till at closing", "Sales", "Cash"),
                Entry(0, shop, false, 21_375, today, 610, "Fresh Farms", "Vegetables and fruit", "Supplies", "Card"),
                Entry(0, shop, true, 79_900, today.minusDays(1), 1085, "", "Till at closing", "Sales", "Cash"),
                Entry(0, shop, false, 36_000, today.minusDays(1), 720, "Sam", "Weekly wages", "Wages", "Bank transfer"),
                Entry(0, shop, false, 4_510, today.minusDays(1), 560, "", "Van fuel", "Transport", "Card"),
                Entry(0, person, false, 45_000, today, 700, "Maya", "Bulk order, pay later", "Sales", ""),
            ).forEach { app.repository.save(it) }
        }
        waitFor("Corner shop")
        capture("books")
        screen.onNodeWithText("Corner shop").performClick()
        waitFor("Fresh Farms")
        capture("book")
        screen.onNodeWithText("Summary").performClick()
        waitFor("Where money went")
        capture("summary")
        screen.onNodeWithText("Entries").performClick()
        waitFor("Fresh Farms")
        screen.onNodeWithText("Fresh Farms").performClick()
        waitFor("213.75")
        capture("entry")
        screen.onNodeWithText("213.75").performClick()
        screen.onNodeWithContentDescription("Plus").performClick()
        listOf("5", "0").forEach { screen.onNodeWithText(it).performClick() }
        waitFor("= $263.75")
        capture("calculator")
        screen.onNodeWithContentDescription("Close").performClick()
        waitFor("Discard this entry?")
        screen.onNodeWithText("Discard").performClick()
        waitFor("Balance")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Maya Catering")
        screen.onNodeWithContentDescription("Settings").performClick()
        waitFor("Save a backup")
        capture("settings")
        screen.onNodeWithText("Choose a currency").performClick()
        waitFor("Pakistani Rupee")
        capture("currency")
        screen.onNodeWithText("Pakistani Rupee").performClick()
        waitFor("Currency: PKR (Rs)")
        assertEquals("Rs\u00A01,250.00", app.settings.settings.value.format(125_000))
    }
}

/** Saves pictures of the screens in app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Screenshots(private val folder: String) {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    protected fun waitFor(text: String) = screen.waitUntil(10_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    protected fun capture(name: String, node: SemanticsNodeInteraction = screen.onRoot()) {
        val file = File("build/screenshots/$folder-$name.png").apply { parentFile?.mkdirs() }
        val picture = node.captureToImage().asAndroidBitmap()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
