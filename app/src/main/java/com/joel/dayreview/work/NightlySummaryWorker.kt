package com.joel.dayreview.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
import com.joel.dayreview.MainActivity
import com.joel.dayreview.R
import com.joel.dayreview.data.DayRepository
import com.joel.dayreview.data.SummaryComposer
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Builds the day's paragraph at night and posts it as a notification. */
class NightlySummaryWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val day = DayRepository(applicationContext).load(LocalDate.now())
        notify(applicationContext, SummaryComposer.headline(day), SummaryComposer.compose(day))
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "day_in_review"
        private const val NOTIFICATION_ID = 1001
        private const val WORK_NAME = "nightly-day-in-review"
        val SUMMARY_TIME: LocalTime = LocalTime.of(22, 0)

        /** Schedules (or reschedules) the 22:00 run. Safe to call on every launch. */
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            var firstRun = now.toLocalDate().atTime(SUMMARY_TIME)
            if (!firstRun.isAfter(now)) firstRun = firstRun.plusDays(1)

            val request = PeriodicWorkRequestBuilder<NightlySummaryWorker>(Duration.ofDays(1))
                .setInitialDelay(Duration.between(now, firstRun))
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun notify(context: Context, title: String, body: String) {
            createChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_review)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nightly review",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Your one-paragraph summary of the day" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

/** Re-arms the nightly job after a reboot, since WorkManager needs the app to be started once. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            NightlySummaryWorker.schedule(context)
        }
    }
}
