package app.daystride.update

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import app.daystride.BuildConfig
import app.daystride.R
import app.daystride.data.HttpFailure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

data class UpdateState(
    val checking: Boolean = false,
    val checked: Boolean = false,
    val release: Release? = null,
    val progress: Float? = null,
    val ready: Boolean = false,
    val message: String? = null,
)

class UpdateController(context: Context, private val scope: CoroutineScope) {
    val installer = ApkInstaller(context)
    val state = MutableStateFlow(UpdateState())
    private val prefs = context.getSharedPreferences("releases", Context.MODE_PRIVATE)
    private val appName = context.getString(R.string.app_name)
    private val installed = BuildConfig.VERSION_NAME.removeSuffix("-dev")
    private var task: Job? = null

    fun check(previews: Boolean, automatic: Boolean = false) {
        if (task?.isActive == true || (automatic && BuildConfig.DEBUG)) return
        val now = System.currentTimeMillis()
        val fresh = now - prefs.getLong("checked", 0) in 0 until 86_400_000L &&
            prefs.getString("installed", null) == installed && prefs.getBoolean("previews", true) == previews
        val cached = Releases.cached(prefs.getString("asset", null), installed, previews)
        if (automatic && fresh) {
            // Restore the badge and any verified APK after process death, without another network call.
            if (cached != null && state.value.release == null) task = scope.launch {
                state.value = UpdateState(release = cached, ready = downloaded(cached))
            }
            return
        }
        state.value = UpdateState(checking = true)
        task = scope.launch {
            // Rate-limit failures too. A user-initiated check always bypasses this timestamp.
            prefs.edit {
                putLong("checked", now)
                putString("installed", installed)
                putBoolean("previews", previews)
            }
            try {
                val release = withContext(Dispatchers.IO) { Releases.fetch(installed, previews) }
                withContext(Dispatchers.IO) { installer.clean(release) }
                prefs.edit { putString("asset", release?.let { Json.encodeToString(it) }) }
                state.value = UpdateState(checked = true, release = release, ready = downloaded(release))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val text = if (e is HttpFailure && e.status in listOf(403, 429))
                    "GitHub is limiting requests. Try again later." else "Couldn’t reach GitHub. Check your connection and try again."
                state.value = UpdateState(release = cached, ready = downloaded(cached), message = text)
            }
        }
    }

    private suspend fun downloaded(release: Release?) = release != null && withContext(Dispatchers.IO) {
        runCatching { installer.verify(release) }.getOrDefault(false)
    }

    fun download() {
        val release = state.value.release ?: return
        if (task?.isActive == true) return
        state.update { it.copy(progress = 0f, message = null) }
        task = scope.launch {
            try {
                installer.download(release) { progress -> state.update { it.copy(progress = progress) } }
                state.update { it.copy(ready = true, progress = null) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val text = if (e is SecurityException) "This file didn’t match the signed $appName release. It was discarded."
                    else "Download interrupted. Check your connection and try again."
                state.update { it.copy(progress = null, message = text) }
            }
        }
    }

    fun cancel() {
        task?.cancel()
        state.update { it.copy(progress = null, checking = false) }
    }

    fun install(open: (Intent) -> Unit) {
        val release = state.value.release ?: return
        if (task?.isActive == true || !state.value.ready) return
        task = scope.launch {
            try {
                if (!withContext(Dispatchers.IO) { installer.verify(release) }) {
                    state.update { it.copy(ready = false, message = "This file is missing or changed. Download a fresh copy.") }
                } else if (installer.allowed()) open(installer.installIntent(release))
                else state.update { it.copy(message = "Allow installs from $appName to continue.") }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.update { it.copy(message = "Couldn’t open the installer. You can also download the APK from GitHub.") }
            }
        }
    }
}
