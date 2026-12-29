package app.daystride.steps

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.daystride.data.*
import java.time.LocalDate
import java.time.Period

object StepTracker {
    val permissions = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    fun healthStatus(context: Context) = HealthConnectClient.getSdkStatus(context)
    fun hasCounter(context: Context) = context.getSystemService(SensorManager::class.java)
        ?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun hasPermission(context: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

    fun start(context: Context) {
        check(hasPermission(context) && hasCounter(context))
        ContextCompat.startForegroundService(context, Intent(context, StepService::class.java))
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, StepService::class.java))
    }

    suspend fun sync(context: Context, dao: JournalDao): Int {
        check(healthStatus(context) == HealthConnectClient.SDK_AVAILABLE)
        val client = HealthConnectClient.getOrCreate(context)
        if (!client.permissionController.getGrantedPermissions().containsAll(permissions)) {
            throw SecurityException("Steps permission is off")
        }
        // Aggregate providers together so Health Connect can apply device priority and deduplication.
        val today = LocalDate.now()
        val from = today.minusDays(29)
        val rows = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(from.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            )
        )
        val now = System.currentTimeMillis()
        val totals = rows.mapNotNull { row ->
            row.result[StepsRecord.COUNT_TOTAL]?.let {
                StepReading(row.startTime.toLocalDate().toEpochDay(), StepSource.HealthConnect, it.coerceIn(0, 999999).toInt(), now)
            }
        }
        dao.replaceHealthDays(from.toEpochDay(), today.toEpochDay(), totals)
        return totals.size
    }
}
