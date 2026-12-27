package com.tillmark.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Receipt photos, shrunk to a readable size and kept in the app's private storage. */
class Receipts(private val context: Context) {
    private val folder = File(context.filesDir, "receipts").apply { mkdirs() }
    private val cameraFolder = File(context.cacheDir, "camera")

    fun file(name: String) = File(folder, File(name).name)

    fun newName() = "${UUID.randomUUID()}.jpg"

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun newCameraUri(): Uri {
        cameraFolder.mkdirs()
        return uriFor(File(cameraFolder, "photo.jpg"))
    }

    /** Copies the photo in and returns the name to store with the entry. */
    suspend fun import(source: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = decode(ImageDecoder.createSource(context.contentResolver, source), MAX_SIDE)
        val name = newName()
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        name
    }

    suspend fun load(name: String, maxSide: Int = MAX_SIDE): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { decode(ImageDecoder.createSource(file(name)), maxSide) }.getOrNull()
    }

    suspend fun duplicate(name: String): String? = withContext(Dispatchers.IO) {
        val source = file(name)
        if (!source.exists()) return@withContext null
        newName().also { source.copyTo(file(it)) }
    }

    suspend fun deleteUnused(used: List<String>) = withContext(Dispatchers.IO) {
        val keep = used.toSet()
        folder.listFiles().orEmpty().filter { it.name !in keep }.forEach { it.delete() }
    }

    private fun decode(source: ImageDecoder.Source, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = maxSide.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
        }

    private companion object {
        const val MAX_SIDE = 1600
    }
}
