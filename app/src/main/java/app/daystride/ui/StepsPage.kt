package app.daystride.ui

import android.Manifest
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.daystride.*
import app.daystride.R
import app.daystride.data.*
import app.daystride.steps.StepTracker

@Composable
fun StepsPage(model: JournalModel, state: Loaded) {
    val appName = stringResource(R.string.app_name)
    val context = LocalContext.current
    val source = state.prefs.stepSource
    var status by remember { mutableIntStateOf(StepTracker.healthStatus(context)) }
    var hasPermission by remember { mutableStateOf(StepTracker.hasPermission(context)) }
    val counter = remember { StepTracker.hasCounter(context) }
    var showSettings by remember { mutableStateOf(false) }
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = StepTracker.hasPermission(context)
        if (hasPermission) {
            model.selectSource(StepSource.Phone)
            showSettings = false
        } else {
            model.stepStatus = "Physical activity access is off. Enable it in Android settings or enter counts manually."
            showSettings = true
        }
    }
    val healthPermission = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { result ->
        if (result.containsAll(StepTracker.permissions)) model.selectSource(StepSource.HealthConnect)
        else model.stepStatus = "Read access wasn’t granted. You can change this in Health Connect."
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        status = StepTracker.healthStatus(context)
        hasPermission = StepTracker.hasPermission(context)
    }
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { model.message("This action isn’t available on this device.") }
    }

    Frame("Steps", model::back, action = {
        RoundButton(R.drawable.ic_target, "Edit goals") { model.push(Page.Goals) }
    }) {
        Hint(state.date.dateString("EEEE, MMMM d"))
        StepOverview(model, state, canOpen = false)
        val manual = state.day.manualSteps
        ActionButton(if (manual == null) "Enter daily total" else "Edit manual total", icon = R.drawable.ic_pencil) {
            model.push(Page.Edit(Kind.Steps, manual))
        }
        if (manual != null) Hint("Manual total shown for this day. Delete that entry to use device steps.")
        SectionTitle("Automatic tracking")
        model.stepStatus?.let { Notice(it) }
        SurfaceCard {
            val hasHealth = status == HealthConnectClient.SDK_AVAILABLE
            val isConnected = source == StepSource.HealthConnect
            InfoRow(
                R.drawable.ic_heart_pulse, "Health Connect",
                when (status) {
                    HealthConnectClient.SDK_AVAILABLE -> "Read up to 30 days of daily steps from your phone and connected apps while $appName is open."
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "Install or update Health Connect to sync steps."
                    else -> "Health Connect isn’t available on this device."
                },
                tint = colors.berry,
                end = if (isConnected) ({ Glyph(R.drawable.ic_circle_check, colors.primary, description = "Selected source") }) else null,
            )
            Column(Modifier.padding(start = 15.dp, end = 15.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasHealth) {
                    ActionButton(if (isConnected) "Sync steps" else "Allow step access", icon = R.drawable.ic_refresh_cw, quiet = true) {
                        if (isConnected) model.syncHealth(true)
                        else runCatching { healthPermission.launch(StepTracker.permissions) }
                            .onFailure { model.message("Open Health Connect to manage read access.") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton({ open(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }) { Text("Manage access", style = label) }
                        TextButton({ model.push(Page.Privacy) }) { Text("Privacy", style = label) }
                    }
                } else if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
                    ActionButton("Get Health Connect", quiet = true) {
                        open(Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata".toUri()))
                    }
                }
            }
        }
        SurfaceCard {
            val phone = source == StepSource.Phone
            InfoRow(
                R.drawable.ic_smartphone, "Phone sensor",
                if (counter) "Count from now with the phone’s step counter. Runs with a notification while enabled. Reopen $appName after reboot."
                else "No hardware step counter detected. Use Health Connect or enter your daily total.",
                tint = colors.blue,
                end = if (phone) ({ Glyph(R.drawable.ic_circle_check, colors.primary, description = "Selected source") }) else null,
            )
            if (counter) Column(Modifier.padding(start = 15.dp, end = 15.dp, bottom = 14.dp)) {
                ActionButton(if (phone && hasPermission) "Restart sensor" else "Use phone sensor", quiet = true) {
                    val permissions = buildList {
                        if (Build.VERSION.SDK_INT >= 29 && !hasPermission) add(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (Build.VERSION.SDK_INT >= 33 && !Reminder.allowed(context)) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (permissions.isEmpty()) model.selectSource(StepSource.Phone)
                    else phonePermission.launch(permissions.toTypedArray())
                }
                if (showSettings) TextButton({
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                }) { Text("Open app settings") }
            }
        }
        if (source != StepSource.Manual) {
            ActionButton("Turn off automatic tracking", quiet = true) { model.selectSource(StepSource.Manual) }
        }
        Hint("$appName uses one daily total at a time. Switching sources keeps older records. To revoke Health Connect access, open Manage access.")
    }
}
