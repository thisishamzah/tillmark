package com.tillmark.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tillmark.app.data.BookEntity
import com.tillmark.app.data.BookSummary
import com.tillmark.app.data.Settings
import com.tillmark.app.export.Report
import com.tillmark.app.export.ReportKind
import com.tillmark.app.export.Reports
import com.tillmark.core.Entry
import java.util.concurrent.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A line at the bottom of the screen, with an optional Undo. */
class Message(val text: String, val undo: (() -> Unit)? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TillmarkApp
    private val repository = app.repository

    val receipts = app.receipts
    val settings: StateFlow<Settings> = app.settings.settings

    /** Null until the first read finishes. */
    val books: StateFlow<List<BookSummary>?> = shared(repository.books, null)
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
                run("Could not bring the entry back") { repository.restoreEntry(entry) }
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

    fun attach(photo: Uri, onAttached: (String) -> Unit) = run("Could not read that photo") {
        onAttached(receipts.import(photo))
    }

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

    fun cleanUpReceipts() = run("Could not tidy up old photos") { repository.cleanUpReceipts() }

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
}
