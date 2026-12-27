package com.tillmark.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class LightScreenshotTest : Screenshots("light")

@Config(sdk = [35], qualifiers = "w400dp-h860dp-night-xhdpi")
class DarkScreenshotTest : Screenshots("dark")

/** Opens every screen with sample books and saves a picture of it in app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Screenshots(private val folder: String) {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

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
        screen.onNodeWithContentDescription("Close").performClick()
        waitFor("Balance")
        screen.onNodeWithContentDescription("Back").performClick()
        waitFor("Maya Catering")
        screen.onNodeWithContentDescription("Settings").performClick()
        waitFor("Save a backup")
        capture("settings")
    }

    private fun waitFor(text: String) = screen.waitUntil(10_000) {
        screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun capture(name: String) {
        val file = File("build/screenshots/$folder-$name.png").apply { parentFile?.mkdirs() }
        val picture = screen.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
