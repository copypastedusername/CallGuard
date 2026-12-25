package com.spamcallsblocker

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ShizukuRelease(val tag: String, val apkUrl: String, val sha256: String?, val size: Long)

/** Downloads and installs the latest official Shizuku APK from GitHub Releases. */
object ShizukuInstaller {
    const val enabled = true

    sealed interface State {
        data object Idle : State
        data object NeedsPermission : State
        data object Checking : State
        data class Downloading(val tag: String, val percent: Int) : State
        data object Installing : State
        data class Failed(@StringRes val message: Int) : State
    }

    private const val LATEST_URL = "https://api.github.com/repos/RikkaApps/Shizuku/releases/latest"
    private const val ALLOWED_PREFIX = "https://github.com/RikkaApps/Shizuku/releases/download/"
    private const val APK_NAME = "shizuku.apk"
    private const val ACTION_STATUS = "com.spamcallsblocker.SHIZUKU_INSTALL_STATUS"
    private const val TIMEOUT_MS = 20_000

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var pendingAfterPermission = false

    fun downloadAndInstall(context: Context) {
        val app = context.applicationContext
        if (ShizukuAccess.isInstalled(app)) {
            pendingAfterPermission = false
            _state.value = State.Idle
            return
        }
        val current = _state.value
        if (current is State.Checking || current is State.Downloading || current is State.Installing) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            pendingAfterPermission = true
            _state.value = State.NeedsPermission
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${app.packageName}".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.recoverCatching {
                context.startActivity(
                    com.spamcallsblocker.ui.Setup.appInfo(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        pendingAfterPermission = false
        startDownload(app)
    }

    fun onResume(context: Context) {
        val app = context.applicationContext
        if (ShizukuAccess.isInstalled(app)) {
            pendingAfterPermission = false
            _state.value = State.Idle
            return
        }
        if (pendingAfterPermission && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || app.packageManager.canRequestPackageInstalls())) {
            pendingAfterPermission = false
            startDownload(app)
        }
    }

    internal fun parseRelease(json: String): ShizukuRelease? {
        val root = JSONObject(json)
        val tag = root.optString("tag_name")
        val assets = root.optJSONArray("assets") ?: return null
        var fallback: ShizukuRelease? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val url = asset.optString("browser_download_url")
            if (!url.startsWith(ALLOWED_PREFIX)) continue
            val digest = asset.optString("digest")
            val sha256 = digest.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            val candidate = ShizukuRelease(tag = tag, apkUrl = url, sha256 = sha256, size = asset.optLong("size"))
            if (name.contains("release", ignoreCase = true)) return candidate
            if (fallback == null) fallback = candidate
        }
        return fallback
    }

    private fun startDownload(app: Context) {
        _state.value = State.Checking
        Thread {
            val file = File(app.cacheDir, APK_NAME)
            try {
                val json = open(LATEST_URL, acceptJson = true).use { conn ->
                    conn.inputStream.use { it.readBytes().decodeToString() }
                }
                val release = parseRelease(json)
                if (release == null) {
                    _state.value = State.Failed(R.string.shizuku_install_error_no_apk)
                    return@Thread
                }
                _state.value = State.Downloading(release.tag, if (release.size > 0) 0 else -1)
                saveApk(release, file)
                if (release.sha256 != null && !release.sha256.equals(sha256(file), ignoreCase = true)) {
                    file.delete()
                    _state.value = State.Failed(R.string.shizuku_install_error_damaged)
                    return@Thread
                }
                @Suppress("DEPRECATION")
                val pkg = app.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName
                if (pkg != ShizukuAccess.PACKAGE) {
                    file.delete()
                    _state.value = State.Failed(R.string.shizuku_install_error_damaged)
                    return@Thread
                }
                _state.value = State.Installing
                startInstall(app, file)
            } catch (e: Exception) {
                file.delete()
                Log.w(CnapInCallService.TAG, "Shizuku download failed", e)
                _state.value = State.Failed(R.string.shizuku_install_error_network)
            }
        }.start()
    }

    private fun open(url: String, acceptJson: Boolean): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        if (acceptJson) connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "CallGuard")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            error("HTTP $code for $url")
        }
        return connection
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try {
            block(this)
        } finally {
            disconnect()
        }

    private fun saveApk(release: ShizukuRelease, file: File) {
        open(release.apkUrl, acceptJson = false).use { conn ->
            val expectedSize = release.size.takeIf { it > 0 } ?: conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    var shown = if (expectedSize > 0) 0 else -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                        if (expectedSize > 0) {
                            val percent = (total * 100 / expectedSize).toInt().coerceIn(0, 100)
                            if (percent != shown) {
                                shown = percent
                                _state.value = State.Downloading(release.tag, percent)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun startInstall(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setAppPackageName(ShizukuAccess.PACKAGE) }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite(APK_NAME, 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // The installer fills in the status extras, so this PendingIntent must stay mutable.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val status = PendingIntent.getBroadcast(
                context, sessionId,
                Intent(context, ShizukuInstallReceiver::class.java).setAction(ACTION_STATUS),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(status.intentSender)
        }
        file.delete()
    }

    internal fun onInstallStatus(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = State.Idle
            else -> {
                Log.w(CnapInCallService.TAG, "Shizuku install failed: $status $message")
                _state.value = State.Failed(R.string.shizuku_install_error_failed)
            }
        }
    }
}

class ShizukuInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ShizukuInstaller.onInstallStatus(context, intent)
}
