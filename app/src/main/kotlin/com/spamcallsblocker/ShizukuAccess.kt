package com.spamcallsblocker

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.util.concurrent.TimeUnit

object ShizukuAccess {
    const val PACKAGE = "moe.shizuku.privileged.api"
    const val DOWNLOAD_URL = "https://github.com/RikkaApps/Shizuku/releases/latest"
    private const val REQUEST_CODE = 4701
    private const val TIMEOUT_SECONDS = 30L

    enum class Outcome { GRANTED, DENIED, NOT_RUNNING, FAILED }

    internal interface Client {
        fun isRunning(): Boolean
        fun checkSelfPermission(): Int
        fun addRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener)
        fun removeRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener)
        fun requestPermission(requestCode: Int)
        fun grantInBackground(onDone: (Outcome) -> Unit)
    }

    @Volatile
    private var activeListener: Shizuku.OnRequestPermissionResultListener? = null

    fun isInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

    fun grantCallAccess(context: Context, onDone: (Outcome) -> Unit) {
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        val client = object : Client {
            override fun isRunning(): Boolean = ShizukuAccess.isRunning()
            override fun checkSelfPermission(): Int = Shizuku.checkSelfPermission()
            override fun addRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener) {
                Shizuku.addRequestPermissionResultListener(listener, main)
            }
            override fun removeRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener) {
                runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            }
            override fun requestPermission(requestCode: Int) = Shizuku.requestPermission(requestCode)
            override fun grantInBackground(onDone: (Outcome) -> Unit) = runInBackground(app, main, onDone)
        }
        grantCallAccess(
            client = client,
            warn = { message, error -> Log.w(CnapInCallService.TAG, message, error) },
            onDone = onDone,
        )
    }

    internal fun grantCallAccess(
        client: Client,
        warn: (String, Throwable) -> Unit = { _, _ -> },
        onDone: (Outcome) -> Unit,
    ) {
        if (!client.isRunning()) {
            onDone(Outcome.NOT_RUNNING)
            return
        }
        val permission = runCatching { client.checkSelfPermission() }
            .onFailure { error ->
                warn("Shizuku permission check failed", error)
                onDone(if (client.isRunning()) Outcome.FAILED else Outcome.NOT_RUNNING)
            }
            .getOrElse { return }
        if (permission == PackageManager.PERMISSION_GRANTED) {
            client.grantInBackground(onDone)
            return
        }
        activeListener?.let { previous ->
            runCatching { client.removeRequestPermissionResultListener(previous) }
            activeListener = null
        }
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != REQUEST_CODE) return
                runCatching { client.removeRequestPermissionResultListener(this) }
                if (activeListener === this) activeListener = null
                if (grantResult == PackageManager.PERMISSION_GRANTED) client.grantInBackground(onDone)
                else onDone(Outcome.DENIED)
            }
        }
        activeListener = listener
        runCatching {
            client.addRequestPermissionResultListener(listener)
            client.requestPermission(REQUEST_CODE)
        }.onFailure { error ->
            runCatching { client.removeRequestPermissionResultListener(listener) }
            if (activeListener === listener) activeListener = null
            warn("Shizuku permission request failed", error)
            onDone(if (client.isRunning()) Outcome.FAILED else Outcome.NOT_RUNNING)
        }
    }

    private fun runInBackground(context: Context, main: Handler, onDone: (Outcome) -> Unit) {
        Thread {
            val outcome = runCatching {
                run("appops", "set", context.packageName, "MANAGE_ONGOING_CALLS", "allow")
                val granted = com.spamcallsblocker.ui.Setup.hasCallAccess(context)
                if (granted) {
                    runBestEffort("dumpsys", "deviceidle", "whitelist", "+${context.packageName}")
                    runBestEffort("appops", "set", context.packageName, "RUN_IN_BACKGROUND", "allow")
                    runBestEffort("appops", "set", context.packageName, "RUN_ANY_IN_BACKGROUND", "allow")
                }
                if (granted) Outcome.GRANTED else Outcome.FAILED
            }.onFailure { Log.w(CnapInCallService.TAG, "Shizuku grant failed", it) }
                .getOrDefault(Outcome.FAILED)
            main.post { onDone(outcome) }
        }.start()
    }

    private fun runBestEffort(vararg command: String) {
        runCatching { run(*command) }
            .onFailure { Log.w(CnapInCallService.TAG, "Shizuku optional command failed: ${command.joinToString(" ")}", it) }
    }

    /** newProcess is private in Shizuku's API; kept in proguard-rules.pro. */
    private fun run(vararg command: String) {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
        ).apply { isAccessible = true }
        val process = method.invoke(null, arrayOf(*command), null, null) as ShizukuRemoteProcess
        // Java's waitFor(timeout) polls exitValue(), which Shizuku's process answers with an error while running.
        val finished = process.waitForTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!finished) process.destroy()
        val output = runCatching { process.inputStream.bufferedReader().readText() + process.errorStream.bufferedReader().readText() }.getOrDefault("")
        Log.i(CnapInCallService.TAG, "Shizuku ${command.first()} exit=${runCatching { process.exitValue() }.getOrNull()} $output")
    }
}
