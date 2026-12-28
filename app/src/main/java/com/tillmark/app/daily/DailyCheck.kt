package com.tillmark.app.daily

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.tillmark.app.MainActivity
import com.tillmark.app.R
import com.tillmark.app.TillmarkApp
import com.tillmark.app.ui.dueLabel
import com.tillmark.core.DueAlert
import com.tillmark.core.DueAlerts
import com.tillmark.core.Entry
import java.time.Instant
import java.time.LocalDate

/** What the app does by itself once a day. */
class DailyCheck(private val app: TillmarkApp) {
    private val prefs = app.getSharedPreferences("daily", Context.MODE_PRIVATE)

    suspend fun run(today: LocalDate) {
        val lastRun = LocalDate.ofEpochDay(prefs.getLong("lastRun", today.minusDays(1).toEpochDay()))
        val added = app.repository.addRepeats(today)
        if (today > lastRun) {
            Notices.added(app, added, app.settings.settings.value::format)
            if (app.settings.settings.value.alerts) {
                Notices.due(app, DueAlerts.of(app.repository.people(), lastRun, today), today, app.settings.settings.value::format)
            }
            val days = app.autoBackup.state.value?.daysWithoutBackup(Instant.now()) ?: 0
            if (days >= 3 && (days - 3) % 7 == 0L) Notices.backupStuck(app, days)
            prefs.edit { putLong("lastRun", today.toEpochDay()) }
        }
    }
}

object Notices {
    const val OPEN_LEDGER = "openLedger"
    private const val DUE = "due"
    private const val OTHER = "other"

    fun areAllowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun makeChannels(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannels(
        listOf(
            NotificationChannel(DUE, "Due dates", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(OTHER, "Repeating entries and backups", NotificationManager.IMPORTANCE_LOW),
        ),
    )

    fun due(context: Context, alerts: List<DueAlert>, today: LocalDate, money: (Long) -> String) {
        if (alerts.isEmpty()) return
        val lines = alerts.map { alert ->
            val who = if (alert.theyOwe) "${alert.name} owes you" else "You owe ${alert.name}"
            "$who ${money(alert.leftMinor)}, ${dueLabel(alert.due, today)}"
        }
        val title = if (lines.size == 1) "A payment needs a look" else "${lines.size} payments need a look"
        post(context, 1, DUE, title, lines, opensLedger = true)
    }

    fun added(context: Context, entries: List<Entry>, money: (Long) -> String) {
        if (entries.isEmpty()) return
        val lines = entries.map { entry ->
            val what = entry.remark.ifBlank { entry.party }.ifBlank { entry.category }.ifBlank { if (entry.isIn) "Money in" else "Money out" }
            "$what, ${money(entry.amountMinor)}"
        }
        post(context, 2, OTHER, if (lines.size == 1) "Repeating entry added" else "${lines.size} repeating entries added", lines)
    }

    fun backupStuck(context: Context, days: Long) = post(
        context, 3, OTHER, "No backup for $days days", listOf("Open Settings in Tillmark to see what is wrong."),
    )

    private fun post(context: Context, id: Int, channel: String, title: String, lines: List<String>, opensLedger: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(OPEN_LEDGER, opensLedger)
        fun base() = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_book).setContentTitle(title)
        // Names and amounts stay off the lock screen when the phone hides private details there.
        val hidden: Notification = base().build()
        val shown = base().setContentText(lines.first())
            .setStyle(NotificationCompat.InboxStyle().also { style -> lines.take(6).forEach(style::addLine) })
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(hidden).setAutoCancel(true).build()
        NotificationManagerCompat.from(context).notify(id, shown)
    }
}
