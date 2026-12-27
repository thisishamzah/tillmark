package com.tillmark.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tillmark.core.Attachment
import com.tillmark.core.Entry
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** True for a book kept for one customer or supplier, where the balance is a debt. */
    val isPerson: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val isIn: Boolean,
    val amountMinor: Long,
    val epochDay: Long,
    val minuteOfDay: Int,
    val party: String,
    val remark: String,
    val category: String,
    val mode: String,
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entryId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    val file: String,
    val name: String,
)

data class EntryWithAttachments(
    @Embedded val entry: EntryEntity,
    @Relation(parentColumn = "id", entityColumn = "entryId") val attachments: List<AttachmentEntity>,
)

data class BookSummary(
    val id: Long,
    val name: String,
    val isPerson: Boolean,
    val updatedAt: Long,
    val balanceMinor: Long,
    val entryCount: Int,
)

fun EntryWithAttachments.toEntry() = Entry(
    entry.id, entry.bookId, entry.isIn, entry.amountMinor, LocalDate.ofEpochDay(entry.epochDay), entry.minuteOfDay,
    entry.party, entry.remark, entry.category, entry.mode,
    attachments.sortedBy { it.id }.map { Attachment(it.file, it.name) },
)

fun Entry.toEntity() = EntryEntity(
    id, bookId, isIn, amountMinor, date.toEpochDay(), minuteOfDay, party, remark, category, mode,
)

@Dao
interface LedgerDao {
    @Query(
        """
        SELECT b.id, b.name, b.isPerson, b.updatedAt,
            COALESCE(SUM(CASE WHEN e.isIn THEN e.amountMinor ELSE -e.amountMinor END), 0) AS balanceMinor,
            COUNT(e.id) AS entryCount
        FROM books b LEFT JOIN entries e ON e.bookId = b.id
        GROUP BY b.id ORDER BY b.updatedAt DESC
        """,
    )
    fun books(): Flow<List<BookSummary>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun book(id: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books ORDER BY id")
    suspend fun allBooks(): List<BookEntity>

    @Transaction
    @Query("SELECT * FROM entries WHERE bookId = :bookId")
    fun entries(bookId: Long): Flow<List<EntryWithAttachments>>

    @Query("SELECT * FROM entries")
    fun allEntries(): Flow<List<EntryEntity>>

    @Transaction
    @Query("SELECT * FROM entries WHERE bookId = :bookId ORDER BY id")
    suspend fun entriesNow(bookId: Long): List<EntryWithAttachments>

    @Transaction
    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun entry(id: Long): EntryWithAttachments?

    @Query("SELECT party FROM entries WHERE party != '' GROUP BY party ORDER BY COUNT(*) DESC LIMIT 200")
    fun parties(): Flow<List<String>>

    @Query("SELECT category FROM entries WHERE category != '' GROUP BY category ORDER BY COUNT(*) DESC LIMIT 100")
    fun categories(): Flow<List<String>>

    @Query("SELECT mode FROM entries WHERE mode != '' GROUP BY mode ORDER BY COUNT(*) DESC LIMIT 50")
    fun modes(): Flow<List<String>>

    @Query("SELECT file FROM attachments")
    suspend fun attachmentFiles(): List<String>

    @Insert
    suspend fun insertBook(book: BookEntity): Long

    @Query("UPDATE books SET name = :name, isPerson = :isPerson, updatedAt = :now WHERE id = :id")
    suspend fun editBook(id: Long, name: String, isPerson: Boolean, now: Long)

    @Query("UPDATE books SET updatedAt = :now WHERE id = :id")
    suspend fun touchBook(id: Long, now: Long)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteBook(id: Long)

    @Insert
    suspend fun insertEntry(entry: EntryEntity): Long

    @Insert
    suspend fun insertAttachments(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE entryId = :entryId")
    suspend fun deleteAttachments(entryId: Long)

    /** Adds the entry when it is new or was deleted, replaces it otherwise, and stores its attachments. */
    @Transaction
    suspend fun saveEntry(entry: Entry) {
        val row = entry.toEntity()
        val id = if (entry.id != 0L && updateEntry(row) > 0) entry.id else insertEntry(row)
        deleteAttachments(id)
        insertAttachments(entry.attachments.map { AttachmentEntity(entryId = id, file = it.file, name = it.name) })
    }

    @Update
    suspend fun updateEntry(entry: EntryEntity): Int

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)
}

/** Version 1 kept one receipt photo in the entry itself. */
private val receiptsToAttachments = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TEMP TABLE old_receipts AS SELECT id, receipt FROM entries WHERE receipt IS NOT NULL")
        db.execSQL(
            "CREATE TABLE entries_new (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, " +
                "`isIn` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, " +
                "`minuteOfDay` INTEGER NOT NULL, `party` TEXT NOT NULL, `remark` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`mode` TEXT NOT NULL, FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        val columns = "id, bookId, isIn, amountMinor, epochDay, minuteOfDay, party, remark, category, mode"
        db.execSQL("INSERT INTO entries_new ($columns) SELECT $columns FROM entries")
        db.execSQL("DROP TABLE entries")
        db.execSQL("ALTER TABLE entries_new RENAME TO entries")
        db.execSQL("CREATE INDEX `index_entries_bookId` ON `entries` (`bookId`)")
        db.execSQL(
            "CREATE TABLE `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entryId` INTEGER NOT NULL, " +
                "`file` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX `index_attachments_entryId` ON `attachments` (`entryId`)")
        db.execSQL("INSERT INTO attachments (entryId, file, name) SELECT id, receipt, 'Receipt photo' FROM old_receipts")
        db.execSQL("DROP TABLE old_receipts")
    }
}

@Database(entities = [BookEntity::class, EntryEntity::class, AttachmentEntity::class], version = 2)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tillmark.db").addMigrations(receiptsToAttachments).build()
    }
}
