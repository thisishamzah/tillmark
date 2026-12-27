package com.tillmark.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tillmark.app.AppViewModel
import com.tillmark.app.export.Report
import com.tillmark.app.export.ReportKind
import com.tillmark.app.export.Reports

@Composable
fun ExportDialog(model: AppViewModel, report: Report, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var kind by rememberSaveable { mutableStateOf(ReportKind.PDF) }
    val whatsApps = remember { Reports.installedWhatsApps(context) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(kind.mime)) { target ->
        if (target != null) {
            model.saveReport(kind, report, target)
            onDismiss()
        }
    }

    fun send(appPackage: String?) = model.shareReport(kind, report, appPackage) { intent: Intent ->
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            model.show("That app could not be opened")
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export or share") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val count = report.lines.size
                Text(
                    "${report.subtitle}, " + if (count == 1) "1 entry" else "$count entries",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column {
                    ReportKind.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(option == kind, role = Role.RadioButton) { kind = option },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(option == kind, null, Modifier.padding(end = 12.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                whatsApps.forEach { app ->
                    Button(
                        { send(app.packageName) }, wide,
                        colors = ButtonDefaults.buttonColors(LocalMoneyColors.current.inButton, Color.White),
                    ) { Text("Send on ${app.label}") }
                }
                OutlinedButton({ send(null) }, wide) { Text(if (whatsApps.isEmpty()) "Share" else "Other apps") }
                OutlinedButton({ save.launch(Reports.fileName(kind, report.bookName)) }, wide) { Text("Save to phone") }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
    )
}
