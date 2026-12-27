package com.tillmark.app

import android.graphics.Bitmap
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.tillmark.app.data.ApiKeyStore
import com.tillmark.app.data.ClaudeReader
import com.tillmark.app.data.Lock
import com.tillmark.app.data.ReadingProblem
import com.tillmark.app.data.Settings
import com.tillmark.app.data.TextReader
import com.tillmark.core.Attachment
import com.tillmark.core.Entry
import com.tillmark.core.Grouping
import com.tillmark.core.ReceiptFacts
import com.tillmark.core.TextRun
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private fun answer(json: String, ending: String = "end_turn") = MockResponse()
    .setHeader("content-type", "application/json")
    .setBody(
        JSONObject(
            """{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-6","content":[{"type":"thinking","thinking":"","signature":"x"}],
            "stop_reason":"$ending","stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":5}}""",
        ).apply { getJSONArray("content").put(JSONObject().put("type", "text").put("text", json)) }.toString(),
    )

private fun refusal(status: Int, type: String, message: String) = MockResponse().setResponseCode(status)
    .setHeader("content-type", "application/json").setHeader("x-should-retry", "false")
    .setBody("""{"type":"error","error":{"type":"$type","message":"$message"}}""")

/** Stands in for the phone's key store, which Robolectric does not have. */
private object TestLock : Lock {
    override fun close(text: String) = text.reversed().toByteArray()
    override fun open(bytes: ByteArray) = String(bytes).reversed()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClaudeReaderTest {
    private val server = MockWebServer().apply { start() }
    private val today = LocalDate.of(2026, 12, 27)

    @After
    fun stop() = server.shutdown()

    private fun read() = ClaudeReader(server.url("/").toString()).read("sk-test", listOf(byteArrayOf(1, 2, 3)), true, today)

    @Test
    fun sendsThePictureAndReadsTheAnswer() {
        server.enqueue(answer("""{"total":"42.50","date":"2026-11-14","shop":"Green Lane Market"}"""))
        assertEquals(ReceiptFacts(4_250, LocalDate.of(2026, 11, 14), "Green Lane Market"), read())
        val sent = server.takeRequest()
        assertEquals("/v1/messages", sent.requestUrl!!.encodedPath)
        assertEquals("Bearer sk-test", sent.getHeader("Authorization"))
        val body = JSONObject(sent.body.readUtf8())
        assertEquals("claude-opus-5-6", body.getString("model"))
        assertEquals("default", body.getString("fallbacks"))
        assertEquals("json_schema", body.getJSONObject("output_config").getJSONObject("format").getString("type"))
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("AQID", content.getJSONObject(0).getJSONObject("source").getString("data"))
        assertTrue(content.getJSONObject(1).getString("text").contains("month first"))
    }

    @Test
    fun missingPartsStayEmpty() {
        server.enqueue(answer("""{"total":null,"date":null,"shop":null}"""))
        assertTrue(read().isEmpty)
    }

    @Test
    fun problemsAreExplained() {
        fun problem() = assertThrows(ReadingProblem::class.java) { read() }.message!!
        server.enqueue(refusal(401, "authentication_error", "invalid x-api-key"))
        assertTrue(problem().contains("did not accept your API key"))
        server.enqueue(refusal(429, "rate_limit_error", "slow down"))
        assertTrue(problem().contains("reached a limit"))
        server.enqueue(refusal(529, "overloaded_error", "overloaded"))
        assertTrue(problem().contains("busy"))
        server.enqueue(refusal(400, "invalid_request_error", "Your credit balance is too low"))
        assertTrue(problem().contains("credit balance is too low"))
        for (ending in listOf("refusal", "max_tokens", "schema_enforcement_failed")) {
            server.enqueue(answer("{", ending))
            assertTrue(problem().contains("could not read this one"))
        }
        server.shutdown()
        assertTrue(problem().contains("Check your connection"))
    }

    @Test
    fun keyIsStoredLockedAndOutsideBackups() {
        val context = RuntimeEnvironment.getApplication()
        ApiKeyStore(context, TestLock).save("sk-ant-secret-1234")
        assertEquals("1234", ApiKeyStore(context, TestLock).savedEnding.value)
        val file = File(context.noBackupFilesDir, "claude-key")
        assertFalse(file.readText().contains("sk-ant"))
        ApiKeyStore(context, TestLock).remove()
        assertFalse(file.exists())
    }
}

/** Switches to online reading, saves a key and reads a receipt with it. */
@Config(sdk = [35], qualifiers = "w400dp-h1400dp-xhdpi")
class OnlineReadingTest : Screenshots("light") {
    private val server = MockWebServer().apply { start() }

    @After
    fun stop() = server.shutdown()

    @Test
    fun switchingToClaude() {
        val app = screen.activity.application as TillmarkApp
        app.settings.update(Settings("$", Grouping.THOUSANDS))
        app.claudeKey.lock = TestLock
        app.claude = ClaudeReader(server.url("/").toString())
        var readOnPhone = 0
        app.textReader = TextReader {
            readOnPhone++
            listOf(TextRun("TOTAL 42.50", 0, 0, 200, 20))
        }
        runBlocking {
            val book = app.repository.addBook("Corner shop", isPerson = false)
            val photos = (1..2).map { Attachment(app.files.newName("jpg"), "Photo $it") }
            photos.forEach { photo ->
                val picture = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
                app.files.file(photo.file).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            }
            app.repository.save(Entry(0, book, false, 100, LocalDate.now(), 600, remark = "Stock", attachments = photos))
        }
        fun openEntry() {
            waitFor("Corner shop")
            screen.onNodeWithText("Corner shop").performClick()
            waitFor("Stock")
            screen.onNodeWithText("Stock").performClick()
        }
        fun backToBooks() {
            screen.onNodeWithContentDescription("Close").performClick()
            screen.onNodeWithContentDescription("Back").performClick()
        }

        openEntry()
        waitFor("Read receipt")
        screen.onAllNodesWithText("Read receipt")[0].performScrollTo().performClick()
        waitFor("Total read: 42.50")
        assertEquals("nothing is sent while reading on the phone", 0, server.requestCount)
        backToBooks()

        screen.onNodeWithContentDescription("Settings").performClick()
        screen.onNodeWithText("Online with Claude").performScrollTo().performClick()
        capture("settings-online")
        screen.onNode(hasSetTextAction() and hasText("Claude API key")).performScrollTo().performTextInput(" sk-ant-abcd1234 ")
        screen.onNodeWithText("Save key").performScrollTo().performClick()
        waitFor("API key ending in 1234")
        screen.onNodeWithContentDescription("Back").performClick()

        openEntry()
        waitFor("Read with Claude")
        server.enqueue(refusal(401, "authentication_error", "invalid x-api-key"))
        screen.onAllNodesWithText("Read with Claude")[0].performScrollTo().performClick()
        waitFor("Claude did not accept your API key. Check it in Settings.")
        capture("online-problem")
        server.enqueue(answer("""{"total":"8.25","date":null,"shop":"Green Lane Market"}"""))
        screen.onNodeWithText("Try again").performScrollTo().performClick()
        waitFor("Total read: 8.25")
        server.takeRequest()
        assertEquals("Bearer sk-ant-abcd1234", server.takeRequest().getHeader("Authorization"))
        assertEquals("the phone reader stays out of it", 1, readOnPhone)
    }
}
