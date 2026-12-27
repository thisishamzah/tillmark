package com.tillmark.app.data

import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LedgerRepository(private val dao: LedgerDao, private val files: AttachmentStore) {
    val books: Flow<List<BookSummary>> = dao.books()
    val parties: Flow<List<String>> = dao.parties()
    val modes: Flow<List<String>> = dao.modes()

    fun categories(kind: BookKind): Flow<List<String>> = dao.categories(kind)

    /** The monthly limits of a personal book, by category. */
    fun limits(bookId: Long): Flow<Map<String, Long>> =
        dao.limits(bookId).map { rows -> rows.associate { it.category to it.amountMinor } }

    /** Null takes the limit away. */
    suspend fun setLimit(bookId: Long, category: String, amountMinor: Long?) =
        if (amountMinor == null) dao.removeLimit(bookId, category) else dao.setLimit(LimitEntity(bookId, category, amountMinor))

    fun book(id: Long): Flow<BookEntity?> = dao.book(id)

    fun entries(bookId: Long): Flow<List<Entry>> =
        dao.entries(bookId).map { rows -> rows.map(EntryWithAttachments::toEntry) }

    /** Without attachments, which the overview does not need. */
    val allEntries: Flow<List<Entry>> =
        dao.allEntries().map { rows -> rows.map { EntryWithAttachments(it, emptyList()).toEntry() } }

    suspend fun entry(id: Long): Entry? = dao.entry(id)?.toEntry()

    suspend fun addBook(name: String, kind: BookKind = BookKind.BUSINESS): Long {
        val now = System.currentTimeMillis()
        return dao.insertBook(BookEntity(name = name.trim(), kind = kind, createdAt = now, updatedAt = now))
    }

    suspend fun editBook(id: Long, name: String, kind: BookKind) =
        dao.editBook(id, name.trim(), kind, System.currentTimeMillis())

    suspend fun deleteBook(id: Long) {
        dao.deleteBook(id)
        files.deleteUnused(dao.attachmentFiles())
    }

    /** Adds the entry, or replaces the stored one with the same id. */
    suspend fun save(entry: Entry) {
        dao.saveEntry(entry)
        dao.touchBook(entry.bookId, System.currentTimeMillis())
    }

    suspend fun copyTo(entry: Entry, bookId: Long) =
        save(entry.copy(id = 0, bookId = bookId, attachments = entry.attachments.mapNotNull { files.duplicate(it) }))

    /** Its files stay on disk, so [save] can bring the whole entry back. */
    suspend fun deleteEntry(entry: Entry) {
        dao.deleteEntry(entry.id)
        dao.touchBook(entry.bookId, System.currentTimeMillis())
    }

    suspend fun cleanUpFiles() = files.deleteUnused(dao.attachmentFiles())
}
