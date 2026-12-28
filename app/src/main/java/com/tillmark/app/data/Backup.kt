package com.tillmark.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.tillmark.core.BookKind
import com.tillmark.core.Every
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One zip file holding every book, entry and attached file. */
class Backup(
    private val context: Context,
    private val database: AppDatabase,
    private val files: AttachmentStore,
) {
    private val dao = database.dao()

    suspend fun export(target: Uri) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot open the file")
        output.use { read().write(it) }
    }

    /** Everything a backup holds, read at one moment. */
    inner class Contents(private val data: ByteArray, private val photos: List<File>, val bookCount: Int) {
        /** The same for as long as nothing has changed. Attached files never change under one name. */
        val fingerprint: String by lazy {
            MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        }

        fun write(output: OutputStream) {
            val zip = ZipOutputStream(output)
            zip.putNextEntry(ZipEntry(DATA_FILE))
            zip.write(data)
            zip.closeEntry()
            for (photo in photos.filter { it.exists() }) {
                zip.putNextEntry(ZipEntry(PHOTO_FOLDER + photo.name))
                photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    suspend fun read(): Contents = database.withTransaction {
        val photos = mutableListOf<File>()
        val books = JSONArray()
        val repeats = dao.repeatsNow().groupBy { it.bookId }
        for (book in dao.allBooks()) {
            val entries = JSONArray()
            for (entry in dao.entriesNow(book.id)) {
                entry.attachments.forEach { photos += files.file(it.file) }
                entries.put(entry.toJson())
            }
            books.put(
                JSONObject()
                    .put("name", book.name)
                    .put("kind", book.kind.name)
                    .put("createdAt", book.createdAt)
                    .put("updatedAt", book.updatedAt)
                    .put("limits", JSONObject(dao.limitsNow(book.id).associate { it.category to it.amountMinor }))
                    .put("repeats", JSONArray(repeats[book.id].orEmpty().map { it.toJson() }))
                    .put("entries", entries),
            )
        }
        Contents(JSONObject().put("version", VERSION).put("books", books).toString().toByteArray(), photos, books.length())
    }

    /**
     * Adds the books in the file next to the ones already here and returns how many were added.
     * Files get new names, so nothing on the phone is overwritten.
     */
    suspend fun import(source: Uri): Int = withContext(Dispatchers.IO) {
        var data: JSONObject? = null
        val newNames = mutableMapOf<String, String>()
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot open the file")
            ZipInputStream(input).use { zip ->
                while (true) {
                    val item = zip.nextEntry ?: break
                    if (item.name == DATA_FILE) {
                        data = JSONObject(zip.readBytes().decodeToString())
                    } else if (item.name.startsWith(PHOTO_FOLDER) && !item.isDirectory) {
                        val name = files.newName(item.name.substringAfterLast('.'))
                        files.file(name).outputStream().use { zip.copyTo(it) }
                        newNames[item.name.removePrefix(PHOTO_FOLDER)] = name
                    }
                }
            }
            val root = data ?: throw IOException("Not a Tillmark backup")
            if (root.getInt("version") > VERSION) throw IOException("Made by a newer version of Tillmark")
            val books = root.getJSONArray("books")
            database.withTransaction {
                for (i in 0 until books.length()) addBook(books.getJSONObject(i), newNames)
            }
            books.length()
        } catch (failure: Exception) {
            newNames.values.forEach { files.file(it).delete() }
            throw failure
        }
    }

    private suspend fun addBook(json: JSONObject, photoNames: Map<String, String>) {
        val bookId = dao.insertBook(
            BookEntity(
                name = json.getString("name"),
                kind = readKind(json),
                createdAt = json.getLong("createdAt"),
                updatedAt = json.getLong("updatedAt"),
            ),
        )
        json.optJSONObject("limits")?.let { limits ->
            for (category in limits.keys()) dao.setLimit(LimitEntity(bookId, category, limits.getLong(category).also { require(it > 0) }))
        }
        json.optJSONArray("repeats")?.let { repeats ->
            for (i in 0 until repeats.length()) dao.setRepeat(readRepeat(repeats.getJSONObject(i), bookId))
        }
        val entries = json.getJSONArray("entries")
        val newIds = mutableMapOf<Long, Long>()
        val matches = mutableMapOf<Long, Long>()
        for (i in 0 until entries.length()) {
            val item = entries.getJSONObject(i)
            val entryId = dao.insertEntry(
                EntryEntity(
                    bookId = bookId,
                    isIn = item.getBoolean("isIn"),
                    amountMinor = item.getLong("amountMinor").also { require(it > 0) },
                    epochDay = item.getLong("epochDay"),
                    minuteOfDay = item.getInt("minuteOfDay").coerceIn(0, 1439),
                    party = item.optString("party"),
                    remark = item.optString("remark"),
                    category = item.optString("category"),
                    mode = item.optString("mode"),
                    dueEpochDay = if (item.isNull("dueEpochDay")) null else item.getLong("dueEpochDay"),
                ),
            )
            dao.insertAttachments(readAttachments(item, photoNames).map { it.copy(entryId = entryId) })
            if (item.has("id")) newIds[item.getLong("id")] = entryId
            if (item.has("settles")) matches[entryId] = item.getLong("settles")
        }
        for ((payment, target) in matches) newIds[target]?.let { dao.setSettles(payment, it) }
    }

    private fun readRepeat(json: JSONObject, bookId: Long) = RepeatEntity(
        bookId = bookId,
        every = Every.valueOf(json.getString("every")),
        startEpochDay = json.getLong("startEpochDay"),
        done = json.getInt("done").also { require(it > 0) },
        isIn = json.getBoolean("isIn"),
        amountMinor = json.getLong("amountMinor").also { require(it > 0) },
        minuteOfDay = json.getInt("minuteOfDay").coerceIn(0, 1439),
        party = json.optString("party"),
        remark = json.optString("remark"),
        category = json.optString("category"),
        mode = json.optString("mode"),
        dueEpochDay = if (json.isNull("dueEpochDay")) null else json.getLong("dueEpochDay"),
    )

    private fun RepeatEntity.toJson() = JSONObject()
        .put("every", every.name)
        .put("startEpochDay", startEpochDay)
        .put("done", done)
        .put("isIn", isIn)
        .put("amountMinor", amountMinor)
        .put("minuteOfDay", minuteOfDay)
        .put("party", party)
        .put("remark", remark)
        .put("category", category)
        .put("mode", mode)
        .put("dueEpochDay", dueEpochDay)

    /** Before version 3, a backup only said whether a book was for a person. */
    private fun readKind(json: JSONObject): BookKind = when {
        json.has("kind") -> BookKind.valueOf(json.getString("kind"))
        json.getBoolean("isPerson") -> BookKind.PERSON
        else -> BookKind.BUSINESS
    }

    /** Backups from version 1 have a single "receipt" photo instead of a list. */
    private fun readAttachments(item: JSONObject, newNames: Map<String, String>): List<AttachmentEntity> {
        val list = item.optJSONArray("attachments")
            ?: return listOfNotNull(newNames[item.optString("receipt")]?.let { AttachmentEntity(0, 0, it, "Receipt photo") })
        return (0 until list.length()).map(list::getJSONObject).mapNotNull { saved ->
            newNames[saved.getString("file")]?.let { AttachmentEntity(0, 0, it, saved.getString("name")) }
        }
    }

    private fun EntryWithAttachments.toJson() = entry.toJson().put(
        "attachments",
        JSONArray(attachments.map { JSONObject().put("file", it.file).put("name", it.name) }),
    )

    private fun EntryEntity.toJson() = JSONObject()
        .put("id", id)
        .put("settles", settlesId)
        .put("isIn", isIn)
        .put("amountMinor", amountMinor)
        .put("epochDay", epochDay)
        .put("minuteOfDay", minuteOfDay)
        .put("party", party)
        .put("remark", remark)
        .put("category", category)
        .put("mode", mode)
        .put("dueEpochDay", dueEpochDay)

    private companion object {
        const val VERSION = 4
        const val DATA_FILE = "tillmark.json"
        const val PHOTO_FOLDER = "receipts/"
    }
}
