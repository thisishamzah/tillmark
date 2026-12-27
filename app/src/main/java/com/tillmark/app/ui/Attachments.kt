package com.tillmark.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tillmark.app.AppViewModel
import com.tillmark.app.R
import com.tillmark.app.data.Settings
import com.tillmark.core.Attachment
import com.tillmark.core.Money
import com.tillmark.core.ReceiptFacts
import java.time.LocalDate

/** How far the app got with reading one attachment. */
sealed interface Reading {
    data object Busy : Reading
    data object Nothing : Reading
    data class Failed(val why: String) : Reading
    data class Found(val facts: ReceiptFacts) : Reading
}

val AttachmentListSaver = listSaver<List<Attachment>, String>(
    save = { list -> list.flatMap { listOf(it.file, it.name) } },
    restore = { saved -> saved.chunked(2).map { (file, name) -> Attachment(file, name) } },
)

/** What the receipts read so far say together. Several totals are added up. */
data class ReceiptSuggestion(val amounts: List<Long>, val date: LocalDate?, val shop: String?) {
    /** Goes into the amount field as a sum, so each receipt can still be seen and corrected. */
    val amountText: String
        get() = amounts.joinToString("+", transform = Money::toInput).takeIf { it.length <= 40 }
            ?: Money.toInput(amounts.sum())

    companion object {
        fun of(attachments: List<Attachment>, readings: Map<String, Reading>): ReceiptSuggestion? {
            val facts = attachments.mapNotNull { (readings[it.file] as? Reading.Found)?.facts }
            if (facts.isEmpty()) return null
            return ReceiptSuggestion(
                facts.mapNotNull { it.amountMinor }, facts.firstNotNullOfOrNull { it.date }, facts.firstNotNullOfOrNull { it.shop },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttachmentSection(
    model: AppViewModel, attachments: List<Attachment>, readings: Map<String, Reading>, readsOnline: Boolean,
    onAdd: (Attachment) -> Unit, onRead: (Attachment) -> Unit, onRemove: (Attachment) -> Unit,
) {
    val attach = { source: Uri -> model.attach(source, onAdd) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { it.forEach(attach) }
    val pickPdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { it.forEach(attach) }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        cameraUri?.takeIf { taken }?.let(attach)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Receipts and files", style = MaterialTheme.typography.titleMedium)
        if (readsOnline) {
            Text(
                "What you add is sent to Claude to be read. You can change this in Settings.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }
        attachments.forEach { AttachmentRow(model, it, readings[it.file], readsOnline, onRead, onRemove) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({
                val uri = model.files.newCameraUri()
                cameraUri = uri
                try {
                    takePhoto.launch(uri)
                } catch (_: ActivityNotFoundException) {
                    model.show("No camera app was found")
                }
            }) { Text("Take photo") }
            OutlinedButton({
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Add photos") }
            OutlinedButton({
                try {
                    pickPdfs.launch(arrayOf("application/pdf"))
                } catch (_: ActivityNotFoundException) {
                    model.show("No file app was found")
                }
            }) { Text("Add PDF") }
        }
    }
}

@Composable
private fun AttachmentRow(
    model: AppViewModel, attachment: Attachment, reading: Reading?, readsOnline: Boolean,
    onRead: (Attachment) -> Unit, onRemove: (Attachment) -> Unit,
) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    val preview by produceState<Bitmap?>(null, attachment.file) {
        value = runCatching { model.files.pages(attachment, maxSide = 200).firstOrNull() }.getOrNull()
    }

    fun open() {
        if (!attachment.isPdf) {
            isOpen = true
            return
        }
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(model.files.uriFor(model.files.file(attachment.file)), "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(view)
        } catch (_: ActivityNotFoundException) {
            model.show("No app on this phone opens PDF files")
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClickLabel = "Open", onClick = ::open),
            contentAlignment = Alignment.Center,
        ) {
            val picture = preview
            if (picture != null) {
                Image(picture.asImageBitmap(), attachment.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(painterResource(R.drawable.ic_receipt), attachment.name)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(attachment.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val status = when (reading) {
                Reading.Busy -> "Reading..."
                Reading.Nothing -> "Could not read this one"
                is Reading.Failed -> reading.why
                is Reading.Found -> reading.facts.amountMinor?.let { "Total read: ${Money.format(it)}" } ?: "No total found"
                null -> null
            }
            if (status != null) {
                Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (reading == null || reading is Reading.Failed) {
                val label = if (readsOnline) "Read with Claude" else "Read receipt"
                TextButton({ onRead(attachment) }) { Text(if (reading == null) label else "Try again") }
            }
        }
        BarIcon(R.drawable.ic_close, "Remove ${attachment.name}") { onRemove(attachment) }
    }

    if (isOpen) {
        val full by produceState<Bitmap?>(null, attachment.file) {
            value = runCatching { model.files.pages(attachment).firstOrNull() }.getOrNull()
        }
        Dialog({ isOpen = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = "Close") { isOpen = false }) {
                full?.let { Image(it.asImageBitmap(), attachment.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        }
    }
}

/** Shows what was read before anything in the form changes. Date and shop are null when they are already filled in. */
@Composable
fun SuggestionCard(
    suggestion: ReceiptSuggestion, date: LocalDate?, shop: String?, settings: Settings,
    onFill: () -> Unit, onDismiss: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val ink = MaterialTheme.colorScheme.onPrimaryContainer
        val count = suggestion.amounts.size
        Text(if (count > 1) "Read from $count receipts" else "Read from the receipt", color = ink)
        if (count > 0) {
            Text(settings.format(suggestion.amounts.sum()), color = ink, style = MaterialTheme.typography.headlineMedium.figures)
        }
        if (count > 1) Text(suggestion.amounts.joinToString(" + ") { settings.format(it) }, color = ink)
        listOfNotNull(shop, date?.readable()).forEach { Text(it, color = ink) }
        Text("Check it against the paper before you save.", color = ink, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onFill) { Text("Fill in") }
            TextButton(onDismiss) { Text("Ignore") }
        }
    }
}
