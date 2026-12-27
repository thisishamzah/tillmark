package com.tillmark.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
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
    val receipt: String?,
)

data class BookSummary(
    val id: Long,
    val name: String,
    val isPerson: Boolean,
    val updatedAt: Long,
    val balanceMinor: Long,
    val entryCount: Int,
)

fun EntryEntity.toEntry() = Entry(
    id, bookId, isIn, amountMinor, LocalDate.ofEpochDay(epochDay), minuteOfDay, party, remark, category, mode, receipt,
)

fun Entry.toEntity() = EntryEntity(
    id, bookId, isIn, amountMinor, date.toEpochDay(), minuteOfDay, party, remark, category, mode, receipt,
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

    @Query("SELECT * FROM entries WHERE bookId = :bookId")
    fun entries(bookId: Long): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE bookId = :bookId ORDER BY id")
    suspend fun entriesNow(bookId: Long): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun entry(id: Long): EntryEntity?

    @Query("SELECT party FROM entries WHERE party != '' GROUP BY party ORDER BY COUNT(*) DESC LIMIT 200")
    fun parties(): Flow<List<String>>

    @Query("SELECT category FROM entries WHERE category != '' GROUP BY category ORDER BY COUNT(*) DESC LIMIT 100")
    fun categories(): Flow<List<String>>

    @Query("SELECT mode FROM entries WHERE mode != '' GROUP BY mode ORDER BY COUNT(*) DESC LIMIT 50")
    fun modes(): Flow<List<String>>

    @Query("SELECT receipt FROM entries WHERE receipt IS NOT NULL")
    suspend fun receiptNames(): List<String>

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

    @Update
    suspend fun updateEntry(entry: EntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)
}

@Database(entities = [BookEntity::class, EntryEntity::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tillmark.db").build()
    }
}
