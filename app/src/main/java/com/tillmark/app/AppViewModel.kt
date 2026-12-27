package com.tillmark.app

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tillmark.app.data.BookEntity
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.ReadingProblem
import com.tillmark.app.data.Settings
import com.tillmark.app.export.Report
import com.tillmark.app.export.ReportKind
import com.tillmark.app.export.Reports
import com.tillmark.app.ui.Reading
import com.tillmark.core.Attachment
import com.tillmark.core.Entry
import com.tillmark.core.ReceiptFacts
import com.tillmark.core.ReceiptParser
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** A line at the bottom of the screen, with an optional Undo. */
class Message(val text: String, val undo: (() -> Unit)? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TillmarkApp
    private val repository = app.repository

    val files = app.files
    val settings: StateFlow<Settings> = app.settings.settings
    val claudeKeyEnding: StateFlow<String?> = app.claudeKey.savedEnding

    /** Null until the first read finishes. */
    val books: StateFlow<List<BookSummary>?> = shared(repository.books, null)
    val allEntries: StateFlow<List<Entry>?> = shared(repository.allEntries, null)
    val parties = shared(repository.parties, emptyList())
    val categories = shared(repository.categories, emptyList())
    val modes = shared(repository.modes, emptyList())

    private val messageQueue = Channel<Message>(Channel.BUFFERED)
    val messages: Flow<Message> = messageQueue.receiveAsFlow()

    fun book(id: Long): Flow<BookEntity?> = repository.book(id)
    fun entries(bookId: Long): Flow<List<Entry>> = repository.entries(bookId)
    suspend fun entry(id: Long): Entry? = repository.entry(id)

    fun addBook(name: String, isPerson: Boolean, onAdded: (Long) -> Unit) = run("Could not add the book") {
        onAdded(repository.addBook(name, isPerson))
    }

    fun editBook(id: Long, name: String, isPerson: Boolean) = run("Could not save the book") {
        repository.editBook(id, name, isPerson)
    }

    fun deleteBook(id: Long) = run("Could not delete the book") { repository.deleteBook(id) }

    fun save(entry: Entry, onSaved: () -> Unit) = run("Could not save the entry") {
        repository.save(entry)
        onSaved()
    }

    /** Deletes the entry as it is stored, so Undo does not bring back edits that were never saved. */
    fun deleteStored(id: Long) = run("Could not delete the entry") {
        val entry = repository.entry(id) ?: return@run
        repository.deleteEntry(entry)
        messageQueue.send(
            Message("Entry deleted") {
                run("Could not bring the entry back") { repository.save(entry) }
            },
        )
    }

    fun move(entry: Entry, to: BookSummary) = run("Could not move the entry") {
        repository.save(entry.copy(bookId = to.id))
        messageQueue.send(Message("Moved to ${to.name}"))
    }

    fun copy(entry: Entry, to: BookSummary) = run("Could not copy the entry") {
        repository.copyTo(entry, to.id)
        messageQueue.send(Message("Copied to ${to.name}"))
    }

    fun attach(source: Uri, onAttached: (Attachment) -> Unit) =
        run("Could not attach that. Choose a photo or a PDF up to 25 MB.") { onAttached(files.import(source)) }

    /** Reads the attachment where the person chose in Settings. It never switches between the two by itself. */
    suspend fun readReceipt(attachment: Attachment): Reading = try {
        val monthFirst = Locale.getDefault().country in MONTH_FIRST_COUNTRIES
        val pages = files.pages(attachment, maxPages = 3)
        val facts = if (settings.value.readsOnline) {
            readOnline(pages, monthFirst)
        } else {
            ReceiptParser.parse(pages.flatMap { ReceiptParser.rows(app.textReader.read(it)) }, LocalDate.now(), monthFirst)
        }
        if (facts.isEmpty) Reading.Nothing else Reading.Found(facts)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (problem: ReadingProblem) {
        Reading.Failed(problem.message.orEmpty())
    } catch (error: Exception) {
        android.util.Log.w("Tillmark", "Could not read the receipt", error)
        Reading.Nothing
    }

    private suspend fun readOnline(pages: List<Bitmap>, monthFirst: Boolean): ReceiptFacts = withContext(Dispatchers.IO) {
        val key = app.claudeKey.read() ?: throw ReadingProblem("Add your Claude API key in Settings first.")
        val pictures = pages.map { page ->
            ByteArrayOutputStream().also { page.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        }
        runInterruptible { app.claude.read(key, pictures, monthFirst, LocalDate.now()) }
    }

    fun saveClaudeKey(key: String) = run("Could not save the key") {
        withContext(Dispatchers.IO) { app.claudeKey.save(key) }
        messageQueue.send(Message("Key saved"))
    }

    fun removeClaudeKey() = run("Could not remove the key") { app.claudeKey.remove() }

    fun shareReport(kind: ReportKind, report: Report, appPackage: String?, onReady: (Intent) -> Unit) =
        run("Could not make the report") {
            onReady(Reports.share(app, kind, report, settings.value, appPackage))
        }

    fun saveReport(kind: ReportKind, report: Report, target: Uri) = run("Could not save the report") {
        Reports.save(app, target, kind, report, settings.value)
        messageQueue.send(Message("Report saved"))
    }

    fun show(text: String) = run("Something went wrong") { messageQueue.send(Message(text)) }

    fun updateSettings(settings: Settings) = app.settings.update(settings)

    fun exportBackup(target: Uri) = run("Could not write the backup") {
        app.backup.export(target)
        messageQueue.send(Message("Backup saved"))
    }

    fun importBackup(source: Uri) = run("Could not read that backup, so nothing was added") {
        val count = app.backup.import(source)
        messageQueue.send(Message(if (count == 1) "Added 1 book" else "Added $count books"))
    }

    fun cleanUpFiles() = run("Could not tidy up old files") { repository.cleanUpFiles() }

    private fun run(failure: String, work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("Tillmark", failure, error)
                messageQueue.send(Message(failure))
            }
        }
    }

    private fun <T> shared(source: Flow<T>, initial: T): StateFlow<T> =
        source.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private companion object {
        val MONTH_FIRST_COUNTRIES = setOf("US", "PH")
    }
}
