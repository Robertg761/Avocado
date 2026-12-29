package app.daystride.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daystride.*
import app.daystride.R
import app.daystride.data.REPO
import app.daystride.data.REPOSITORY
import kotlin.math.roundToInt

@Composable
fun UpdatesPage(model: JournalModel, state: Loaded) {
    val appName = stringResource(R.string.app_name)
    val context = LocalContext.current
    val manager = model.updates
    val update by manager.state.collectAsStateWithLifecycle()
    val p = state.prefs
    val release = update.release
    val progress = update.progress
    val busy = update.checking || progress != null
    var allowed by remember { mutableStateOf(manager.installer.allowed()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allowed = manager.installer.allowed()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = manager.installer.allowed() }
    fun browse(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            .onFailure { model.message("No browser available.") }
    }

    Frame("App updates", model::back) {
        SurfaceCard {
            Column(Modifier.fillMaxWidth().padding(19.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    BadgeIcon(when {
                        release != null -> R.drawable.ic_download
                        update.checked -> R.drawable.ic_circle_check
                        else -> R.drawable.ic_github
                    }, colors.primary, 49.dp)
                    Column(Modifier.weight(1f)) {
                        Text(when {
                            update.checking -> "Checking GitHub…"
                            update.ready -> "Ready to install"
                            release != null -> "Update available"
                            update.checked -> "Up to date"
                            else -> appName
                        }, style = section)
                        Hint("Installed · ${BuildConfig.VERSION_NAME}")
                    }
                }
                if (update.checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                update.message?.let { Notice(it, R.drawable.ic_circle_alert, colors.danger) }
                if (release != null) {
                    Line()
                    Text("Version ${release.name}", style = strong)
                    Hint("Signed APK · ${(release.size / 1_048_576.0).short()} MB")
                    if (release.notes.isNotBlank()) Text(release.notes, style = body)
                    when {
                        BuildConfig.DEBUG -> Notice("This development build has a separate app ID. Use the signed GitHub APK for installs.")
                        progress != null -> {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (progress >= 1f) "Verifying…" else "Downloading · ${(progress * 100).roundToInt()}%",
                                    style = label, modifier = Modifier.weight(1f))
                                TextButton(manager::cancel) { Text("Cancel") }
                            }
                        }
                        !update.ready -> ActionButton("Download update", icon = R.drawable.ic_download) { manager.download() }
                        !allowed -> {
                            Notice("The file and signing certificate match. Allow installs from $appName, then return here to confirm the update.",
                                R.drawable.ic_shield_check)
                            ActionButton("Allow installs", icon = R.drawable.ic_settings) {
                                runCatching { permission.launch(manager.installer.permissionIntent()) }
                                    .onFailure { model.message("Open Android Settings → Install unknown apps → $appName.") }
                            }
                        }
                        else -> ActionButton("Install update", icon = R.drawable.ic_circle_arrow_up) {
                            manager.install { context.startActivity(it) }
                        }
                    }
                    TextButton({ browse(release.page) }) { Text("View this release on GitHub") }
                }
                if (release == null || !busy) {
                    ActionButton(if (update.checking) "Checking…" else "Check for updates", icon = R.drawable.ic_refresh_cw,
                        enabled = !busy, quiet = release != null) { manager.check(p.previews) }
                }
            }
        }
        SectionTitle("Update preferences")
        SurfaceCard {
            SwitchRow(R.drawable.ic_clock, "Automatic checks", "Check GitHub when you open $appName, up to once a day.", p.autoUpdate) { enabled ->
                model.change { it.copy(autoUpdate = enabled) }
            }
            Line(66.dp)
            SwitchRow(R.drawable.ic_sparkles, "Include prereleases", "Get alpha, beta and release candidate builds as well as stable releases.", p.previews) { enabled ->
                if (busy) model.message("Finish the current check or download first.")
                else {
                    model.change { it.copy(previews = enabled) }
                    manager.check(enabled)
                }
            }
            Line(66.dp)
            InfoRow(R.drawable.ic_github, "All releases", REPO) { browse("$REPOSITORY/releases") }
        }
        Hint("$appName verifies the download, package, version and signing certificate before opening Android’s installer. Updates always require your approval.")
    }
}
