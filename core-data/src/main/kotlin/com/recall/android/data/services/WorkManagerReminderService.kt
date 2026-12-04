package com.recall.android.data.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.recall.android.domain.repository.ReminderService
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Daily study reminder notification scheduler backed by [WorkManager].
 */
class WorkManagerReminderService(
    context: Context,
) : ReminderService {
    private val appContext = context.applicationContext

    override suspend fun authorizationState(): ReminderService.AuthorizationState {
        val notificationsEnabled = NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        if (!notificationsEnabled) {
            return ReminderService.AuthorizationState.DENIED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            return if (granted) {
                ReminderService.AuthorizationState.AUTHORIZED
            } else {
                ReminderService.AuthorizationState.NOT_DETERMINED
            }
        }
        return ReminderService.AuthorizationState.AUTHORIZED
    }

    override suspend fun scheduleDailyReminder(hour: Int, minute: Int) {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        val initialDelayMillis = computeInitialDelayMillis(clampedHour, clampedMinute)

        val request = PeriodicWorkRequestBuilder<DailyStudyReminderWorker>(24L, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override suspend fun cancelDailyReminder() {
        WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    companion object {
        const val UNIQUE_WORK_NAME = "recall_daily_study_reminder"
        const val WORK_TAG = "recall_reminder"
        const val CHANNEL_ID = "recall_daily_reminders"
        const val NOTIFICATION_ID = 4101

        internal fun computeInitialDelayMillis(
            hour: Int,
            minute: Int,
            now: LocalDateTime = LocalDateTime.now(),
        ): Long {
            val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            var nextRun = now.with(targetTime)
            if (!nextRun.isAfter(now)) {
                nextRun = nextRun.plusDays(1)
            }
            return Duration.between(now, nextRun).toMillis().coerceAtLeast(1_000L)
        }
    }
}

class DailyStudyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val manager = NotificationManagerCompat.from(applicationContext)
        if (!manager.areNotificationsEnabled()) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        ensureNotificationChannel()

        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
        val pendingIntent = launchIntent?.let { intent ->
            PendingIntent.getActivity(
                applicationContext,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(applicationContext, WorkManagerReminderService.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Time to study")
            .setContentText("Your cards are waiting — keep your streak alive.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()

        runCatching {
            manager.notify(WorkManagerReminderService.NOTIFICATION_ID, notification)
        }
        return Result.success()
    }

    private fun ensureNotificationChannel() {
        val sysManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (sysManager.getNotificationChannel(WorkManagerReminderService.CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                WorkManagerReminderService.CHANNEL_ID,
                "Daily study reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Daily reminders to review due flashcards and keep your streak alive."
            }
            sysManager.createNotificationChannel(channel)
        }
    }
}
