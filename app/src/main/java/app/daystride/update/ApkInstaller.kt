package app.daystride.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.daystride.data.connection
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Downloads only a canonical Daystride asset into private cache. Android still prompts on install. */
class ApkInstaller(private val context: Context) {
    private val directory = File(context.cacheDir, "updates")
    private val pm = context.packageManager
    private fun apk(release: Release) = File(directory, "Daystride-${release.name}.apk")

    fun clean(keep: Release? = null) {
        directory.listFiles()?.filterNot { keep != null && it == apk(keep) }?.forEach { it.delete() }
    }

    suspend fun download(release: Release, report: (Float) -> Unit) = withContext(Dispatchers.IO) {
        directory.mkdirs()
        clean()
        val partial = File.createTempFile("incoming-", ".part", directory)
        val request = connection(release.url)
        try {
            request.setRequestProperty("Accept-Encoding", "identity")
            if (request.responseCode != 200) throw IOException("Download failed")
            request.inputStream.buffered().use { input ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(65536)
                    var total = 0L
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        ensureActive()
                        if (count == -1) break
                        total += count
                        if (total > release.size) throw IOException("Unexpected download length")
                        output.write(buffer, 0, count)
                        report(total.toFloat() / release.size)
                    }
                }
            }
            val destination = apk(release)
            ensureActive()
            check(partial.renameTo(destination))
            if (!verify(release)) {
                destination.delete()
                throw SecurityException("Update verification failed")
            }
        } finally {
            request.disconnect()
            partial.delete()
        }
    }

    @Suppress("DEPRECATION")
    fun verify(release: Release): Boolean {
        val file = apk(release)
        if (!file.isFile || file.length() != release.size) return false
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = stream.read(buffer)
                if (count == -1) break
                sha.update(buffer, 0, count)
            }
        }
        if (sha.digest().joinToString("") { "%02x".format(it) } != release.sha256) return false
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val next = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
        if (next.packageName != context.packageName || next.versionName != release.name) return false
        if (PackageInfoCompat.getLongVersionCode(next) <= PackageInfoCompat.getLongVersionCode(installed)) return false
        val signed = installed.certificates()
        return signed.isNotEmpty() && signed == next.certificates()
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.certificates() = if (Build.VERSION.SDK_INT >= 28)
        signingInfo?.apkContentsSigners?.toSet().orEmpty() else signatures?.toSet().orEmpty()

    fun allowed() = pm.canRequestPackageInstalls()

    fun permissionIntent() = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()
    )

    fun installIntent(release: Release): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk(release))
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
