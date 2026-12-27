package com.tillmark.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One zip file holding every book, entry and receipt photo. */
class Backup(
    private val context: Context,
    private val database: AppDatabase,
    private val receipts: Receipts,
) {
    private val dao = database.dao()

    suspend fun export(target: Uri) = withContext(Dispatchers.IO) {
        val photos = mutableListOf<File>()
        val books = JSONArray()
        for (book in dao.allBooks()) {
            val entries = JSONArray()
            for (entry in dao.entriesNow(book.id)) {
                entry.receipt?.let { photos += receipts.file(it) }
                entries.put(entry.toJson())
            }
            books.put(
                JSONObject()
                    .put("name", book.name)
                    .put("isPerson", book.isPerson)
                    .put("createdAt", book.createdAt)
                    .put("updatedAt", book.updatedAt)
                    .put("entries", entries),
            )
        }
        val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot open the file")
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(DATA_FILE))
            zip.write(JSONObject().put("version", VERSION).put("books", books).toString().toByteArray())
            zip.closeEntry()
            for (photo in photos.filter { it.exists() }) {
                zip.putNextEntry(ZipEntry(PHOTO_FOLDER + photo.name))
                photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Adds the books in the file next to the ones already here and returns how many were added.
     * Photos get new names, so nothing on the phone is overwritten.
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
                        val name = receipts.newName()
                        receipts.file(name).outputStream().use { zip.copyTo(it) }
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
            newNames.values.forEach { receipts.file(it).delete() }
            throw failure
        }
    }

    private suspend fun addBook(json: JSONObject, photoNames: Map<String, String>) {
        val bookId = dao.insertBook(
            BookEntity(
                name = json.getString("name"),
                isPerson = json.getBoolean("isPerson"),
                createdAt = json.getLong("createdAt"),
                updatedAt = json.getLong("updatedAt"),
            ),
        )
        val entries = json.getJSONArray("entries")
        for (i in 0 until entries.length()) {
            val item = entries.getJSONObject(i)
            dao.insertEntry(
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
                    receipt = photoNames[item.optString("receipt")],
                ),
            )
        }
    }

    private fun EntryEntity.toJson() = JSONObject()
        .put("isIn", isIn)
        .put("amountMinor", amountMinor)
        .put("epochDay", epochDay)
        .put("minuteOfDay", minuteOfDay)
        .put("party", party)
        .put("remark", remark)
        .put("category", category)
        .put("mode", mode)
        .put("receipt", receipt)

    private companion object {
        const val VERSION = 1
        const val DATA_FILE = "tillmark.json"
        const val PHOTO_FOLDER = "receipts/"
    }
}
