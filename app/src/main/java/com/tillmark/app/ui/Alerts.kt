package com.tillmark.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tillmark.app.daily.Notices

/** Whether Android lets the app notify, and a function that asks for it. */
@Composable
fun rememberNotificationAccess(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(Notices.areAllowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isAllowed = Notices.areAllowed(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        isAllowed = granted
        // Android stops showing its question after two refusals. Only its own settings can change it then.
        if (!granted) openNotificationSettings(context)
    }
    return isAllowed to {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
    }
}

private fun openNotificationSettings(context: Context) = context.startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
)

/** Offers alerts where due dates are in use and Android has not allowed them yet. */
@Composable
fun AlertsCard(onDismiss: () -> Unit) {
    val (isAllowed, ask) = rememberNotificationAccess()
    if (isAllowed) return
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Get told when money is due", style = MaterialTheme.typography.titleMedium)
        Text("The day before, on the day, and a week later if it is still unpaid.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(ask) { Text("Turn on alerts") }
            TextButton(onDismiss) { Text("Not now") }
        }
    }
}
