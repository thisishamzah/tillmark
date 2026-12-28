package com.tillmark.app

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.tillmark.app.data.AppDatabase
import com.tillmark.app.data.AttachmentStore
import com.tillmark.app.data.Backup
import com.tillmark.app.data.LedgerRepository
import com.tillmark.core.Attachment
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.Every
import java.io.File
import java.time.LocalDate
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

    private fun oldDatabase(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val file = context.getDatabasePath("tillmark.db").apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.tillmark.app.data.AppDatabase/$version.json").readText()).getJSONObject("database")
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
            fill(db)
            db.version = version
        }
    }

    @Test
    fun oldDatabaseKeepsEntriesAndPhotos() {
        oldDatabase(1) { db ->
            db.execSQL("INSERT INTO books VALUES (1, 'Corner shop', 0, 5, 6)")
            db.execSQL("INSERT INTO entries VALUES (7, 1, 0, 2550, 20000, 600, 'Farm', 'Eggs', 'Supplies', 'Cash', 'a.jpg')")
            db.execSQL("INSERT INTO entries VALUES (9, 1, 1, 9900, 20001, 610, '', '', '', '', NULL)")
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

    @Test
    fun everythingFromVersionThreeIsKept() {
        oldDatabase(3) { db ->
            db.execSQL("INSERT INTO books (id, name, kind, createdAt, updatedAt) VALUES (1, 'Shop', 'BUSINESS', 5, 6), (2, 'Maya', 'PERSON', 5, 7), (3, 'My spending', 'PERSONAL', 5, 8)")
            db.execSQL(
                "INSERT INTO entries (id, bookId, isIn, amountMinor, epochDay, minuteOfDay, party, remark, category, mode, dueEpochDay) VALUES " +
                    "(1, 1, 1, 9900, 20000, 600, 'Walk-in', 'Till', 'Sales', 'Cash', NULL), (2, 2, 0, 4500, 20001, 610, '', 'Cakes', '', '', 20031), " +
                    "(3, 3, 0, 700, 20002, 620, 'Market', '', 'Groceries', 'Card', NULL)",
            )
            db.execSQL("INSERT INTO attachments (entryId, file, name) VALUES (2, 'b.pdf', 'Bill')")
            db.execSQL("INSERT INTO limits (bookId, category, amountMinor) VALUES (3, '', 90000)")
        }
        val database = AppDatabase.open(context)
        val repository = LedgerRepository(database.dao(), AttachmentStore(context))
        runBlocking {
            assertEquals(
                listOf(
                    Entry(1, 1, true, 9900, LocalDate.ofEpochDay(20000), 600, "Walk-in", "Till", "Sales", "Cash"),
                    Entry(2, 2, false, 4500, LocalDate.ofEpochDay(20001), 610, "", "Cakes", due = LocalDate.ofEpochDay(20031), attachments = listOf(Attachment("b.pdf", "Bill"))),
                    Entry(3, 3, false, 700, LocalDate.ofEpochDay(20002), 620, "Market", "", "Groceries", "Card"),
                ),
                (1L..3L).map { repository.entry(it)!! },
            )
            assertEquals(mapOf("" to 90000L), repository.limits(3).first())
            assertEquals(listOf("My spending", "Maya", "Shop"), repository.books.first().map { it.name })
            assertTrue(repository.repeats.first().isEmpty())
        }
        database.close()
    }

    @Test
    fun peopleMoveToTheLedger() {
        oldDatabase(2) { db ->
            db.execSQL("INSERT INTO books (id, name, isPerson, createdAt, updatedAt) VALUES (1, 'Corner shop', 0, 5, 6), (2, 'Maya', 1, 5, 7)")
            db.execSQL(
                "INSERT INTO entries (id, bookId, isIn, amountMinor, epochDay, minuteOfDay, party, remark, category, mode) " +
                    "VALUES (3, 2, 0, 4500, 20000, 600, '', 'Cakes', '', '')",
            )
            db.execSQL("INSERT INTO attachments (entryId, file, name) VALUES (3, 'b.pdf', 'Bill')")
        }
        val database = AppDatabase.open(context)
        val repository = LedgerRepository(database.dao(), AttachmentStore(context))
        runBlocking {
            assertEquals(
                mapOf("Corner shop" to BookKind.BUSINESS, "Maya" to BookKind.PERSON),
                repository.books.first().associate { it.name to it.kind },
            )
            val entry = repository.entries(2).first().single()
            assertEquals(listOf(Attachment("b.pdf", "Bill")), entry.attachments)
            assertEquals(null, entry.due)
            val due = LocalDate.of(2027, 1, 5)
            repository.save(entry.copy(due = due))
            assertEquals(due, repository.entry(3)!!.due)
            repository.setLimit(1, "Food", 900)
            repository.deleteBook(1)
            assertTrue("limits go with their book", repository.limits(1).first().isEmpty())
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
        val due = LocalDate.of(2027, 1, 5)
        repository.save(entry.copy(attachments = entry.attachments + pdf, due = due))
        repository.setLimit(shop.id, "", 50_000)
        repository.setLimit(shop.id, "Food", 9_000)
        repository.editBook(shop.id, shop.name, BookKind.PERSONAL)
        val new = File(context.cacheDir, "new.zip").apply { createNewFile() }
        backup.export(Uri.fromFile(new))
        backup.import(Uri.fromFile(new))
        val copy = repository.books.first().first { it.id != shop.id }
        assertEquals(BookKind.PERSONAL, copy.kind)
        assertEquals(mapOf("" to 50_000L, "Food" to 9_000L), repository.limits(copy.id).first())
        assertEquals(due, repository.entries(copy.id).first().single().due)
        val copied = repository.entries(copy.id).first().single().attachments
        assertEquals(listOf("Receipt photo", "Invoice 12.pdf"), copied.map { it.name })
        assertTrue(copied[1].isPdf)
        assertEquals("%PDF", files.file(copied[1].file).readText())
        database.close()
    }

    @Test
    fun matchesAndRepeatsPointAtTheirOwnCopies() = runBlocking {
        val today = LocalDate.of(2026, 12, 28)
        val maya = repository.addBook("Maya", BookKind.PERSON)
        repository.save(Entry(0, maya, false, 100, today.minusDays(9), 600, remark = "First"))
        repository.save(Entry(0, maya, false, 60, today.minusDays(8), 600, remark = "Second"))
        val second = repository.entries(maya).first().first { it.remark == "Second" }
        repository.save(Entry(0, maya, true, 60, today, 600, remark = "Paid", settlesId = second.id))
        repository.saveRepeating(Entry(0, maya, false, 25, today, 600, remark = "Weekly bread", due = today.plusDays(3)), Every.WEEK, today)
        val file = File(context.cacheDir, "all.zip").apply { createNewFile() }
        backup.export(Uri.fromFile(file))
        backup.import(Uri.fromFile(file))

        val copy = repository.books.first().first { it.id != maya }.id
        val entries = repository.entries(copy).first()
        assertEquals(entries.first { it.remark == "Second" }.id, entries.first { it.remark == "Paid" }.settlesId)
        val (original, copied) = repository.repeats.first().sortedBy { it.id }
        assertEquals(original.copy(id = copied.id, entry = original.entry.copy(bookId = copy)), copied)
        database.close()
    }
}
