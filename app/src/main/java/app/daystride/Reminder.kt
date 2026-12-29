package app.daystride

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import app.daystride.data.JournalDatabase
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class Reminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val target = JournalDatabase.get(context).journal().current()?.dailyReminder ?: return Result.success()
        if (target != inputData.getInt("minute", -1)) return Result.success()
        if (allowed(context)) {
            val manager = context.getSystemService(NotificationManager::class.java)!!
            manager.createNotificationChannel(NotificationChannel(NAME, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT))
            val intent = PendingIntent.getActivity(context, 22, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, NAME)
                .setContentTitle("A moment for you")
                .setContentText("Ready for your ${context.getString(R.string.app_name)} check-in?")
                .setContentIntent(intent)
                .setSmallIcon(R.drawable.ic_sunrise)
                .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
            runCatching { manager.notify(223, notification) }
        }
        schedule(context, target, next = true)
        return Result.success()
    }

    companion object {
        private const val NAME = "daily-check-in"

        fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

        fun schedule(context: Context, minute: Int?, next: Boolean = false) {
            val work = WorkManager.getInstance(context)
            if (minute == null) {
                work.cancelUniqueWork(NAME)
                context.getSystemService(NotificationManager::class.java)?.cancel(223)
                return
            }
            val now = ZonedDateTime.now()
            var date = now.withHour(minute / 60).withMinute(minute % 60).withSecond(0).withNano(0)
            if (date <= now) date = date.plusDays(1)
            val job = OneTimeWorkRequestBuilder<Reminder>()
                .setInputData(workDataOf("minute" to minute))
                .setInitialDelay(Duration.between(now, date).toMillis(), TimeUnit.MILLISECONDS).build()
            work.enqueueUniqueWork(NAME, if (next) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, job)
        }
    }
}
