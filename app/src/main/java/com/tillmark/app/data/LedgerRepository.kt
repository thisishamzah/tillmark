package com.tillmark.app.data

import com.tillmark.core.Entry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LedgerRepository(private val dao: LedgerDao, private val receipts: Receipts) {
    val books: Flow<List<BookSummary>> = dao.books()
    val parties: Flow<List<String>> = dao.parties()
    val categories: Flow<List<String>> = dao.categories()
    val modes: Flow<List<String>> = dao.modes()

    fun book(id: Long): Flow<BookEntity?> = dao.book(id)

    fun entries(bookId: Long): Flow<List<Entry>> =
        dao.entries(bookId).map { rows -> rows.map(EntryEntity::toEntry) }

    suspend fun entry(id: Long): Entry? = dao.entry(id)?.toEntry()

    suspend fun addBook(name: String, isPerson: Boolean): Long {
        val now = System.currentTimeMillis()
        return dao.insertBook(BookEntity(name = name.trim(), isPerson = isPerson, createdAt = now, updatedAt = now))
    }

    suspend fun editBook(id: Long, name: String, isPerson: Boolean) =
        dao.editBook(id, name.trim(), isPerson, System.currentTimeMillis())

    suspend fun deleteBook(id: Long) {
        dao.deleteBook(id)
        receipts.deleteUnused(dao.receiptNames())
    }

    /** Adds the entry when its id is 0 and replaces the stored one otherwise. */
    suspend fun save(entry: Entry) {
        if (entry.id == 0L) dao.insertEntry(entry.toEntity()) else dao.updateEntry(entry.toEntity())
        dao.touchBook(entry.bookId, System.currentTimeMillis())
    }

    suspend fun copyTo(entry: Entry, bookId: Long) =
        save(entry.copy(id = 0, bookId = bookId, receipt = entry.receipt?.let { receipts.duplicate(it) }))

    /** The receipt photo stays on disk, so [save] can bring the entry back with it. */
    suspend fun deleteEntry(entry: Entry) {
        dao.deleteEntry(entry.id)
        dao.touchBook(entry.bookId, System.currentTimeMillis())
    }

    suspend fun restoreEntry(entry: Entry) {
        dao.insertEntry(entry.toEntity())
        dao.touchBook(entry.bookId, System.currentTimeMillis())
    }

    suspend fun cleanUpReceipts() = receipts.deleteUnused(dao.receiptNames())
}
