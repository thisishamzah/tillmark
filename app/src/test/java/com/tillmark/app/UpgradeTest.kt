package com.tillmark.app

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.tillmark.app.data.AppDatabase
import com.tillmark.app.data.AttachmentStore
import com.tillmark.app.data.Backup
import com.tillmark.app.data.LedgerRepository
import com.tillmark.core.Attachment
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Books made with version 1 must open in this one with nothing lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpgradeTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun oldDatabaseKeepsEntriesAndPhotos() {
        val file = context.getDatabasePath("tillmark.db").apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.tillmark.app.data.AppDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val name = table.getString("tableName")
                db.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO books VALUES (1, 'Corner shop', 0, 5, 6)")
            db.execSQL("INSERT INTO entries VALUES (7, 1, 0, 2550, 20000, 600, 'Farm', 'Eggs', 'Supplies', 'Cash', 'a.jpg')")
            db.execSQL("INSERT INTO entries VALUES (9, 1, 1, 9900, 20001, 610, '', '', '', '', NULL)")
            db.version = 1
        }
        val database = AppDatabase.open(context)
        val repository = LedgerRepository(database.dao(), AttachmentStore(context))
        runBlocking {
            val entries = repository.entries(1).first().sortedBy { it.id }
            assertEquals(listOf(7L, 9L), entries.map { it.id })
            assertEquals(listOf(Attachment("a.jpg", "Receipt photo")), entries[0].attachments)
            assertEquals("Eggs", entries[0].remark)
            assertTrue(entries[1].attachments.isEmpty())
            assertEquals(7350L, repository.books.first().single().balanceMinor)

            repository.deleteEntry(entries[0])
            assertEquals(1, repository.entries(1).first().size)
            repository.save(entries[0])
            assertEquals(entries, repository.entries(1).first().sortedBy { it.id })
        }
        database.close()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupFormatTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = AppDatabase.open(context)
    private val files = AttachmentStore(context)
    private val repository = LedgerRepository(database.dao(), files)
    private val backup = Backup(context, database, files)

    @Test
    fun oldAndNewBackupsBringTheirFiles() = runBlocking {
        val old = File(context.cacheDir, "old.zip")
        ZipOutputStream(old.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("tillmark.json"))
            zip.write(
                """{"version":1,"books":[{"name":"Shop","isPerson":false,"createdAt":1,"updatedAt":1,"entries":[
                {"isIn":true,"amountMinor":500,"epochDay":20000,"minuteOfDay":60,"party":"","remark":"","category":"","mode":"","receipt":"x.jpg"}]}]}""".toByteArray(),
            )
            zip.putNextEntry(ZipEntry("receipts/x.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
        }
        assertEquals(1, backup.import(Uri.fromFile(old)))
        val shop = repository.books.first().single()
        val entry = repository.entries(shop.id).first().single()
        assertEquals(3L, files.file(entry.attachments.single().file).length())

        val pdf = Attachment(files.newName("pdf"), "Invoice 12.pdf").also { files.file(it.file).writeText("%PDF") }
        repository.save(entry.copy(attachments = entry.attachments + pdf))
        val new = File(context.cacheDir, "new.zip").apply { createNewFile() }
        backup.export(Uri.fromFile(new))
        backup.import(Uri.fromFile(new))
        val copy = repository.books.first().first { it.id != shop.id }
        val copied = repository.entries(copy.id).first().single().attachments
        assertEquals(listOf("Receipt photo", "Invoice 12.pdf"), copied.map { it.name })
        assertTrue(copied[1].isPdf)
        assertEquals("%PDF", files.file(copied[1].file).readText())
        database.close()
    }
}
