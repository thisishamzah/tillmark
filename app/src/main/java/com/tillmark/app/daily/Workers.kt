package com.tillmark.app.daily

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tillmark.app.TillmarkApp
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val DAILY = "daily"
private const val BACKUP = "backup"
private val MORNING = LocalTime.of(9, 0)

/** Adds repeating entries and raises due dates. */
class DailyWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        DailyCheck(applicationContext as TillmarkApp).run(LocalDate.now())
        return Result.success()
    }
}

class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = when {
        (applicationContext as TillmarkApp).autoBackup.save() -> Result.success()
        runAttemptCount < 3 -> Result.retry()
        // The next day tries again, and the daily check speaks up when this goes on.
        else -> Result.failure()
    }
}

/** Android picks the exact moment, so the morning check can come later when the phone is saving power. */
object Schedule {
    fun daily(context: Context) {
        val now = LocalDateTime.now()
        val today = now.with(MORNING)
        val first = if (now < today) today else today.plusDays(1)
        val work = PeriodicWorkRequestBuilder<DailyWorker>(Duration.ofDays(1)).setInitialDelay(Duration.between(now, first)).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun backup(context: Context, needsNetwork: Boolean) {
        val network = if (needsNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
        val work = PeriodicWorkRequestBuilder<BackupWorker>(Duration.ofDays(1))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(15))
            .setInitialDelay(Duration.ofDays(1)).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(BACKUP, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, work)
    }

    fun stopBackup(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(BACKUP)
    }
}
