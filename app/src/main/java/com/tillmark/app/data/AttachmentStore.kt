package com.tillmark.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tillmark.core.Attachment
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Photos, shrunk to a readable size, and PDF files, kept in the app's private storage. */
class AttachmentStore(private val context: Context) {
    // The folder keeps its first name, so files from earlier versions are found.
    private val folder = File(context.filesDir, "receipts").apply { mkdirs() }
    private val cameraFolder = File(context.cacheDir, "camera")

    fun file(name: String) = File(folder, File(name).name)

    fun newName(extension: String) = "${UUID.randomUUID()}.${if (extension.lowercase() == "pdf") "pdf" else "jpg"}"

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun newCameraUri(): Uri {
        cameraFolder.mkdirs()
        return uriFor(File(cameraFolder, "photo.jpg"))
    }

    suspend fun import(source: Uri): Attachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val isPdf = resolver.getType(source) == PDF || source.path.orEmpty().endsWith(".pdf", ignoreCase = true)
        val name = newName(if (isPdf) "pdf" else "jpg")
        val target = file(name)
        try {
            if (isPdf) {
                copyPdf(source, target)
            } else {
                val bitmap = decode(ImageDecoder.createSource(resolver, source), MAX_SIDE)
                target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            }
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
        Attachment(name, if (isPdf) displayName(source) ?: "PDF file" else "Photo")
    }

    /** Up to [maxPages] pictures: the photo itself, or the first pages of a PDF. */
    suspend fun pages(attachment: Attachment, maxPages: Int = 1, maxSide: Int = MAX_SIDE): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val source = file(attachment.file)
            if (attachment.isPdf) renderPdf(source, maxPages, maxSide)
            else listOf(decode(ImageDecoder.createSource(ByteBuffer.wrap(source.readBytes())), maxSide))
        }

    suspend fun duplicate(attachment: Attachment): Attachment? = withContext(Dispatchers.IO) {
        val source = file(attachment.file)
        if (!source.exists()) return@withContext null
        attachment.copy(file = newName(source.extension)).also { source.copyTo(file(it.file)) }
    }

    suspend fun deleteUnused(used: List<String>) = withContext(Dispatchers.IO) {
        val keep = used.toSet()
        folder.listFiles().orEmpty().filter { it.name !in keep }.forEach { it.delete() }
    }

    private fun copyPdf(source: Uri, target: File) {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot open the file")
        input.use { from ->
            target.outputStream().use { to ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = from.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_PDF_BYTES) throw IOException("The PDF is too large")
                    to.write(buffer, 0, count)
                }
            }
        }
    }

    private fun displayName(source: Uri): String? =
        context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0)?.take(80) else null
        }

    private fun renderPdf(source: File, maxPages: Int, maxSide: Int): List<Bitmap> =
        ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { pdf ->
                (0 until minOf(maxPages, pdf.pageCount)).map { index ->
                    pdf.openPage(index).use { page ->
                        val scale = maxSide.toFloat() / max(page.width, page.height)
                        val width = max(1, (page.width * scale).toInt())
                        val height = max(1, (page.height * scale).toInt())
                        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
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
        const val PDF = "application/pdf"
        const val MAX_SIDE = 2400
        const val MAX_PDF_BYTES = 25L * 1024 * 1024
    }
}
