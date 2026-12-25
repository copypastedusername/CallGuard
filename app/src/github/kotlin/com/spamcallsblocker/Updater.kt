package com.spamcallsblocker

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Release(val tag: String, val apkUrl: String, val sha256: String, val size: Long)

/** Offers an update when the latest release is newer, or has the same version with a different SHA-256. */
object Updater {
    const val enabled = true

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val percent: Int) : State
        data class Failed(@StringRes val message: Int, val release: Release? = null) : State
    }

    private const val LATEST_URL = "https://api.github.com/repos/copypastedusername/CallGuard/releases/latest"
    private const val APK_NAME = "CallGuard.apk"
    private const val TIMEOUT_MS = 20_000
    private const val AUTO_CHECK_MS = 12 * 60 * 60 * 1000L
    private const val MARK_LAST_CHECK = "update_last_check"
    private const val ACTION_STATUS = "com.spamcallsblocker.UPDATE_STATUS"

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    fun check(context: Context, force: Boolean) {
        val app = context.applicationContext
        val current = _state.value
        if (current is State.Checking || current is State.Downloading) return
        val store = Store.get(app)
        val now = System.currentTimeMillis()
        if (!force && now - store.getMark(MARK_LAST_CHECK) < AUTO_CHECK_MS) return
        _state.value = State.Checking
        Thread {
            val result = runCatching {
                val release = parseRelease(download(LATEST_URL).use { it.readBytes().decodeToString() })
                store.setMark(MARK_LAST_CHECK, now)
                when {
                    release == null -> State.Failed(R.string.update_error_no_apk)
                    isUpdateAvailable(release, installedVersion(app), installedHash(app)) -> State.Available(release)
                    else -> State.UpToDate
                }
            }.getOrElse {
                Log.w(CnapInCallService.TAG, "Update check failed", it)
                State.Failed(R.string.update_error_network)
            }
            // A silent check that fails shouldn't leave an error on screen.
            _state.value = if (!force && result is State.Failed) State.Idle else result
        }.start()
    }

    fun install(context: Context, release: Release) {
        val app = context.applicationContext
        if (_state.value is State.Downloading) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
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
        _state.value = State.Downloading(release, 0)
        Thread {
            val file = File(app.cacheDir, APK_NAME)
            val failure = runCatching {
                saveApk(release, file)
                if (!release.sha256.equals(sha256(file), ignoreCase = true)) {
                    R.string.update_error_damaged
                } else {
                    startInstall(app, file)
                    null
                }
            }.getOrElse {
                Log.w(CnapInCallService.TAG, "Update download failed", it)
                R.string.update_error_network
            }
            if (failure != null) {
                file.delete()
                _state.value = State.Failed(failure, release)
            }
        }.start()
    }

    fun parseRelease(json: String): Release? {
        val root = JSONObject(json)
        val assets = root.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") != APK_NAME) continue
            val digest = asset.optString("digest")
            if (!digest.startsWith("sha256:")) return null
            val apkUrl = asset.optString("browser_download_url")
            if (!apkUrl.startsWith("https://github.com/copypastedusername/CallGuard/releases/download/")) return null
            return Release(
                tag = root.optString("tag_name"),
                apkUrl = apkUrl,
                sha256 = digest.removePrefix("sha256:").lowercase(),
                size = asset.optLong("size"),
            )
        }
        return null
    }

    internal fun isUpdateAvailable(release: Release, installedVersion: String?, installedSha256: String): Boolean {
        val cmp = installedVersion?.let { compareVersions(release.tag, it) }
        return when {
            cmp == null -> !release.sha256.equals(installedSha256, ignoreCase = true)
            cmp < 0 -> false
            cmp > 0 -> true
            else -> !release.sha256.equals(installedSha256, ignoreCase = true)
        }
    }

    internal fun compareVersions(a: String, b: String): Int? {
        val left = parseVersion(a) ?: return null
        val right = parseVersion(b) ?: return null
        val count = maxOf(left.size, right.size)
        for (i in 0 until count) {
            val diff = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parseVersion(raw: String): List<Int>? {
        val trimmed = raw.trim()
        val noPrefix = if (trimmed.startsWith('v', ignoreCase = true)) trimmed.drop(1) else trimmed
        val core = noPrefix.substringBefore('-').substringBefore('+')
        if (core.isEmpty()) return null
        val parts = core.split('.')
        val numbers = ArrayList<Int>(parts.size)
        for (part in parts) {
            val n = part.toIntOrNull() ?: return null
            if (n < 0) return null
            numbers += n
        }
        return numbers
    }

    @Suppress("DEPRECATION")
    private fun installedVersion(context: Context): String? =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()

    private fun installedHash(context: Context): String = sha256(File(context.applicationInfo.sourceDir))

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

    private fun download(url: String): InputStream {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "CallGuard")
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            error("HTTP $code for $url")
        }
        return connection.inputStream
    }

    private fun saveApk(release: Release, file: File) {
        download(release.apkUrl).use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                var shown = -1
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    total += read
                    val percent = if (release.size > 0) (total * 100 / release.size).toInt().coerceIn(0, 100) else 0
                    if (percent != shown) {
                        shown = percent
                        _state.value = State.Downloading(release, percent)
                    }
                }
            }
        }
    }

    private fun startInstall(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setAppPackageName(context.packageName) }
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
                Intent(context, UpdateReceiver::class.java).setAction(ACTION_STATUS),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(status.intentSender)
        }
        file.delete()
    }

    internal fun onInstallStatus(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val release = (_state.value as? State.Downloading)?.release
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> _state.value = State.UpToDate
            PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = release?.let { State.Available(it) } ?: State.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                val isDowngrade = message.contains("VERSION_DOWNGRADE", ignoreCase = true)
                if (isDowngrade) {
                    Log.w(CnapInCallService.TAG, "Update install failed: $status $message")
                    _state.value = State.Failed(R.string.update_error_install, release)
                } else {
                    _state.value = State.Failed(R.string.update_error_signature, release)
                }
            }
            else -> {
                Log.w(CnapInCallService.TAG, "Update install failed: $status $message")
                _state.value = State.Failed(R.string.update_error_install, release)
            }
        }
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onInstallStatus(context, intent)
}
