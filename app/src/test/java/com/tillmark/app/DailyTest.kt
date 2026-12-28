package com.tillmark.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.tillmark.app.daily.DailyCheck
import com.tillmark.core.BookKind
import com.tillmark.core.Entry
import com.tillmark.core.Every
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DailyCheckTest {
    private val app = RuntimeEnvironment.getApplication() as TillmarkApp
    private val today = LocalDate.of(2026, 12, 28)

    private fun notices(): Map<Int, List<String>> {
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        return listOf(1, 2, 3).mapNotNull { id ->
            manager.getNotification(id)?.let { id to it.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)!!.map(CharSequence::toString) }
        }.toMap()
    }

    @Test
    fun repeatsAreAddedOnceAndDueDatesRaised() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val maya = app.repository.addBook("Maya", BookKind.PERSON)
        app.repository.save(Entry(0, maya, false, 9_500, today.minusDays(5), 600, remark = "Cakes", due = today.plusDays(1)))
        val shop = app.repository.addBook("Shop")
        app.repository.saveRepeating(Entry(0, shop, false, 90_000, today.minusMonths(1), 540, remark = "Rent"), Every.MONTH, today.minusMonths(1))

        DailyCheck(app).run(today)
        assertEquals(listOf(today, today.minusMonths(1)), app.repository.entries(shop).first().map { it.date }.sortedDescending())
        val shown = notices()
        assertTrue(shown.toString(), shown.getValue(1).single().matches(Regex("Maya owes you .*95\\.00, due tomorrow")))
        assertTrue(shown.toString(), shown.getValue(2).single().startsWith("Rent, "))

        app.getSystemService(NotificationManager::class.java).cancelAll()
        repeat(3) { DailyCheck(app).run(today) }
        app.repository.addRepeats(today)
        assertEquals(2, app.repository.entries(shop).first().size)
        assertTrue(notices().isEmpty())
    }
}

/** Stands in for a cloud drive. */
class FakeDrive : ContentProvider() {
    var isGone = false
    val file by lazy { File(context!!.cacheDir, "drive.zip").apply { createNewFile() } }
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (isGone) throw java.io.FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }
    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { if (!isGone) addRow(arrayOf("Books.zip")) }
    override fun getType(uri: Uri) = "application/zip"
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, new: ContentValues?, where: String?, values: Array<String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBackupTest {
    private val app = RuntimeEnvironment.getApplication() as TillmarkApp

    @Test
    fun keepsOneFileUpToDateAndSaysWhenItCannot() = runBlocking {
        val drive = Robolectric.setupContentProvider(FakeDrive::class.java, "drive")
        val target = Uri.parse("content://drive/1")
        app.autoBackup.start(target)
        assertEquals("Books.zip", app.autoBackup.state.value!!.name)
        assertFalse(app.autoBackup.state.value!!.isOnThisPhone)

        drive.file.writeText("the last good backup")
        assertTrue(app.autoBackup.save())
        assertEquals("an empty app replaces nothing", "the last good backup", drive.file.readText())

        val shop = app.repository.addBook("Shop")
        app.repository.save(Entry(0, shop, true, 500, LocalDate.now(), 60, remark = "Till"))
        assertTrue(app.autoBackup.save())
        assertEquals(1, app.backup.import(target))
        assertEquals(listOf(500L, 500L), app.repository.books.first().map { it.balanceMinor })

        assertTrue(app.autoBackup.save())
        val before = drive.file.readBytes()
        drive.file.setLastModified(1_000)
        assertTrue(app.autoBackup.save())
        assertEquals("unchanged books are not sent again", 1_000, drive.file.lastModified())
        assertTrue(before.isNotEmpty())

        drive.isGone = true
        assertFalse(app.autoBackup.save())
        assertTrue(app.autoBackup.state.value!!.hasFailed)
        app.autoBackup.stop()
        assertNull(app.autoBackup.state.value)
    }
}
