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
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tillmark.core.Attachment
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.Every
import com.tillmark.core.Repeat
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: BookKind,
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
    val dueEpochDay: Long? = null,
    /** Not a foreign key, so Undo after deleting the paid entry finds the match again. */
    val settlesId: Long? = null,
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

/** The most to spend in a month from a personal book, in total or on one category. */
@Entity(
    tableName = "limits",
    primaryKeys = ["bookId", "category"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LimitEntity(
    val bookId: Long,
    /** [com.tillmark.core.Spending.WHOLE_MONTH] for the limit on everything together. */
    val category: String,
    val amountMinor: Long,
)

@Entity(
    tableName = "repeats",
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
data class RepeatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val every: Every,
    val startEpochDay: Long,
    val done: Int,
    val isIn: Boolean,
    val amountMinor: Long,
    val minuteOfDay: Int,
    val party: String,
    val remark: String,
    val category: String,
    val mode: String,
    val dueEpochDay: Long?,
)

fun RepeatEntity.toRepeat() = LocalDate.ofEpochDay(startEpochDay).let { start ->
    Repeat(
        id, every, start, done,
        Entry(
            0, bookId, isIn, amountMinor, start, minuteOfDay, party, remark, category, mode,
            due = dueEpochDay?.let(LocalDate::ofEpochDay),
        ),
    )
}

fun Repeat.toEntity() = RepeatEntity(
    id, entry.bookId, every, start.toEpochDay(), done, entry.isIn, entry.amountMinor, entry.minuteOfDay,
    entry.party, entry.remark, entry.category, entry.mode, entry.due?.toEpochDay(),
)

data class EntryWithAttachments(
    @Embedded val entry: EntryEntity,
    @Relation(parentColumn = "id", entityColumn = "entryId") val attachments: List<AttachmentEntity>,
)

data class BookSummary(
    val id: Long,
    val name: String,
    val kind: BookKind,
    val updatedAt: Long,
    val balanceMinor: Long,
    val entryCount: Int,
)

fun EntryWithAttachments.toEntry() = Entry(
    entry.id, entry.bookId, entry.isIn, entry.amountMinor, LocalDate.ofEpochDay(entry.epochDay), entry.minuteOfDay,
    entry.party, entry.remark, entry.category, entry.mode,
    attachments.sortedBy { it.id }.map { Attachment(it.file, it.name) }, entry.dueEpochDay?.let(LocalDate::ofEpochDay),
    entry.settlesId,
)

fun Entry.toEntity() = EntryEntity(
    id, bookId, isIn, amountMinor, date.toEpochDay(), minuteOfDay, party, remark, category, mode, due?.toEpochDay(),
    settlesId,
)

@Dao
interface LedgerDao {
    @Query(
        """
        SELECT b.id, b.name, b.kind, b.updatedAt,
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

    /** Categories used in books of one kind, so shop categories stay out of personal spending. */
    @Query(
        """
        SELECT e.category FROM entries e JOIN books b ON b.id = e.bookId
        WHERE e.category != '' AND b.kind = :kind GROUP BY e.category ORDER BY COUNT(*) DESC LIMIT 100
        """,
    )
    fun categories(kind: BookKind): Flow<List<String>>

    @Query("SELECT * FROM limits WHERE bookId = :bookId")
    fun limits(bookId: Long): Flow<List<LimitEntity>>

    @Query("SELECT * FROM limits WHERE bookId = :bookId ORDER BY category")
    suspend fun limitsNow(bookId: Long): List<LimitEntity>

    @Upsert
    suspend fun setLimit(limit: LimitEntity)

    @Query("DELETE FROM limits WHERE bookId = :bookId AND category = :category")
    suspend fun removeLimit(bookId: Long, category: String)

    @Query("SELECT * FROM repeats")
    fun repeats(): Flow<List<RepeatEntity>>

    @Query("SELECT * FROM repeats")
    suspend fun repeatsNow(): List<RepeatEntity>

    @Upsert
    suspend fun setRepeat(repeat: RepeatEntity)

    @Query("DELETE FROM repeats WHERE id = :id")
    suspend fun deleteRepeat(id: Long)

    /** Adds every entry that has come due and moves its repeat along, both or neither. */
    @Transaction
    suspend fun addRepeats(today: LocalDate): List<Entry> = repeatsNow().flatMap { row ->
        val (entries, moved) = row.toRepeat().catchUp(today)
        if (entries.isNotEmpty()) {
            entries.forEach { insertEntry(it.toEntity()) }
            setRepeat(moved.toEntity())
            touchBook(row.bookId, System.currentTimeMillis())
        }
        entries
    }

    @Transaction
    suspend fun saveRepeating(entry: Entry, repeat: Repeat) {
        saveEntry(entry)
        setRepeat(repeat.toEntity())
    }

    @Query("UPDATE entries SET settlesId = :settlesId WHERE id = :id")
    suspend fun setSettles(id: Long, settlesId: Long)

    @Query("SELECT * FROM entries")
    suspend fun allEntriesNow(): List<EntryEntity>

    @Query("SELECT mode FROM entries WHERE mode != '' GROUP BY mode ORDER BY COUNT(*) DESC LIMIT 50")
    fun modes(): Flow<List<String>>

    @Query("SELECT file FROM attachments")
    suspend fun attachmentFiles(): List<String>

    @Insert
    suspend fun insertBook(book: BookEntity): Long

    @Query("UPDATE books SET name = :name, kind = :kind, updatedAt = :now WHERE id = :id")
    suspend fun editBook(id: Long, name: String, kind: BookKind, now: Long)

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

/** Version 2 only told people apart from other books, and had no due dates or limits. */
private val kindsAndLimits = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE books_new (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO books_new (id, name, kind, createdAt, updatedAt) " +
                "SELECT id, name, CASE WHEN isPerson THEN 'PERSON' ELSE 'BUSINESS' END, createdAt, updatedAt FROM books",
        )
        db.execSQL("DROP TABLE books")
        db.execSQL("ALTER TABLE books_new RENAME TO books")
        db.execSQL("ALTER TABLE entries ADD COLUMN `dueEpochDay` INTEGER")
        db.execSQL(
            "CREATE TABLE `limits` (`bookId` INTEGER NOT NULL, `category` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                "PRIMARY KEY(`bookId`, `category`), " +
                "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
    }
}

/** Version 3 had no repeating entries, and payments could not be matched to an entry. */
private val repeatsAndMatches = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN `settlesId` INTEGER")
        db.execSQL(
            "CREATE TABLE `repeats` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, " +
                "`every` TEXT NOT NULL, `startEpochDay` INTEGER NOT NULL, `done` INTEGER NOT NULL, `isIn` INTEGER NOT NULL, " +
                "`amountMinor` INTEGER NOT NULL, `minuteOfDay` INTEGER NOT NULL, `party` TEXT NOT NULL, `remark` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `mode` TEXT NOT NULL, `dueEpochDay` INTEGER, " +
                "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX `index_repeats_bookId` ON `repeats` (`bookId`)")
    }
}

@Database(
    entities = [BookEntity::class, EntryEntity::class, AttachmentEntity::class, LimitEntity::class, RepeatEntity::class],
    version = 4,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tillmark.db")
                .addMigrations(receiptsToAttachments, kindsAndLimits, repeatsAndMatches).build()
    }
}
