package app.daystride

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.daystride.data.JournalDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Android may finish installing while the app is closed. Setup itself always runs in MainActivity. */
class ProfileUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED || !Reminder.allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val prefs = JournalDatabase.get(context).journal().current()
                if (opened || prefs?.profile != null) return@launch
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "Profile setup", NotificationManager.IMPORTANCE_DEFAULT))
                val open = PendingIntent.getActivity(context, ID, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                val appName = context.getString(R.string.app_name)
                val prompt = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_sunrise)
                    .setContentTitle("$appName updated")
                    .setContentText("Open $appName to set up your nutrition profile.")
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                manager.notify(ID, prompt)
            } catch (_: Exception) {
                // If notifications or storage are unavailable, launch still checks the saved profile.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val CHANNEL = "profile-setup"
        private const val ID = 224
        // Package replacement starts a new process. Opening the app can race the Room read above.
        private var opened = false

        fun onAppOpened(context: Context) {
            opened = true
            context.getSystemService(NotificationManager::class.java)?.cancel(ID)
        }
    }
}
