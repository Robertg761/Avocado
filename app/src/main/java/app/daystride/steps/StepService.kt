package app.daystride.steps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.daystride.MainActivity
import app.daystride.R
import app.daystride.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.time.Instant
import java.time.ZoneId

/** Optional, user-started foreground service. No GPS, accelerometer polling or wake locks. */
class StepService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(SensorManager::class.java)!! }
    private val dao by lazy { JournalDatabase.get(this).journal() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val samples = Channel<CounterSample>(Channel.UNLIMITED)
    private var listening = false
    private val boot by lazy { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || !StepTracker.hasPermission(this)) {
            disable()
            return START_NOT_STICKY
        }
        if (listening) return START_STICKY
        val channel = "phone-steps"
        getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
            NotificationChannel(channel, "Phone steps", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 11, Intent(this, StepService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_footprints)
            .setContentTitle("${getString(R.string.app_name)} is counting steps")
            .setContentText("Using your phone’s step sensor")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setSilent(true)
            .build()
        runCatching {
            val serviceType = if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
            ServiceCompat.startForeground(this, 101, notification, serviceType)
            val sensor = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: error("Step counter unavailable")
            listening = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 10_000_000)
            check(listening)
        }.onFailure {
            disable()
            return START_NOT_STICKY
        }
        scope.launch {
            if (dao.current()?.stepSource != StepSource.Phone) stopSelf()
            else for (sample in samples) dao.record(sample)
        }
        return START_STICKY
    }

    private fun disable() {
        scope.launch {
            if (dao.current()?.stepSource == StepSource.Phone) {
                dao.change { it.copy(stepSource = StepSource.Manual) }
            }
            stopSelf()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val age = (SystemClock.elapsedRealtimeNanos() - event.timestamp).coerceAtLeast(0L) / 1_000_000
        val time = System.currentTimeMillis() - age
        val day = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val count = event.values.firstOrNull()?.takeIf { it.isFinite() && it >= 0 }?.toInt() ?: return
        samples.trySend(CounterSample(day = day, value = count, boot = boot, timestamp = time))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onDestroy() {
        if (listening) sensors.unregisterListener(this)
        samples.close()
        scope.cancel()
        super.onDestroy()
    }

    companion object { private const val STOP = "app.daystride.STOP_STEPS" }
}
