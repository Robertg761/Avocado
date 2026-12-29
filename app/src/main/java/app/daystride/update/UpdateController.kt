package app.daystride.update

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import app.daystride.BuildConfig
import app.daystride.data.HttpFailure
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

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
    private val installed = BuildConfig.VERSION_NAME.removeSuffix("-dev")
    private var task: Job? = null

    fun check(previews: Boolean, automatic: Boolean = false) {
        if (task?.isActive == true) return
        val now = System.currentTimeMillis()
        if (automatic && (BuildConfig.DEBUG || state.value.release != null ||
                now - prefs.getLong("checked", 0) in 0 until 86_400_000L && !prefs.getBoolean("available", false))) return
        state.value = UpdateState(checking = true)
        task = scope.launch {
            try {
                val release = withContext(Dispatchers.IO) { Releases.fetch(installed, previews) }
                val ready = withContext(Dispatchers.IO) {
                    installer.clean(release)
                    release != null && installer.verify(release)
                }
                prefs.edit {
                    putLong("checked", now)
                    putBoolean("available", release != null)
                }
                state.value = UpdateState(checked = true, release = release, ready = ready)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val text = if (e is HttpFailure && e.status in listOf(403, 429))
                    "GitHub is limiting requests. Try again later." else "Couldn’t reach GitHub. Check your connection and try again."
                state.value = UpdateState(message = text)
            }
        }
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
                val text = if (e is SecurityException) "This file didn’t match the signed Daystride release. It was discarded."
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
                else state.update { it.copy(message = "Allow installs from Daystride to continue.") }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.update { it.copy(message = "Couldn’t open the installer. You can also download the APK from GitHub.") }
            }
        }
    }
}
