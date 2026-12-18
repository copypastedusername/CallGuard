package com.spamcallsblocker

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object Root {
    private const val TIMEOUT_SECONDS = 60L
    private const val MODULE_ID = "callguard_system"
    private const val MODULE_DIR = "/data/adb/modules/$MODULE_ID"
    private const val APP_DIR = "$MODULE_DIR/system/priv-app/CallGuard"
    private const val PERMISSIONS_DIR = "$MODULE_DIR/system/etc/permissions"
    private val SU_PATHS = listOf("/sbin/su", "/system/bin/su", "/system/xbin/su", "/debug_ramdisk/su", "/data/adb/ksu/bin/su", "/data/adb/ap/bin/su")

    enum class Outcome { GRANTED, RESTART_NEEDED, DENIED, FAILED }

    fun isAvailable(): Boolean = SU_PATHS.any { File(it).exists() }

    fun grantCallAccess(context: Context, onDone: (Outcome) -> Unit) {
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            val outcome = runCatching { grantBlocking(app) }
                .onFailure { Log.w(CnapInCallService.TAG, "root grant failed", it) }
                .getOrDefault(Outcome.FAILED)
            main.post { onDone(outcome) }
        }.start()
    }

    /** Android ties the block list to the WRITE_SMS app-op. */
    fun allowPhoneBlockList(context: Context, onDone: (Outcome) -> Unit) =
        inBackground(onDone) { if (setOp(context, "allow")) Outcome.GRANTED else Outcome.DENIED }

    fun resetPhoneBlockList(context: Context, onDone: (Outcome) -> Unit) = inBackground(onDone) {
        PhoneBlockList.removeAll(context)
        if (setOp(context, "default")) Outcome.GRANTED else Outcome.DENIED
    }

    private fun setOp(context: Context, mode: String): Boolean =
        run("appops set ${context.packageName} WRITE_SMS $mode", "id").contains("uid=0")

    private fun inBackground(onDone: (Outcome) -> Unit, work: () -> Outcome) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            val outcome = runCatching(work)
                .onFailure { Log.w(CnapInCallService.TAG, "root command failed", it) }
                .getOrDefault(Outcome.FAILED)
            main.post { onDone(outcome) }
        }.start()
    }

    fun restart() {
        Thread { runCatching { run("svc power reboot || reboot") } }.start()
    }

    private fun grantBlocking(context: Context): Outcome {
        if (!run("id").contains("uid=0")) return Outcome.DENIED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            run("appops set ${context.packageName} MANAGE_ONGOING_CALLS allow")
            return if (com.spamcallsblocker.ui.Setup.hasCallAccess(context)) Outcome.GRANTED else Outcome.FAILED
        }
        val output = run(*systemAppModule(context).toTypedArray(), "test -f $APP_DIR/CallGuard.apk && echo MODULE_OK")
        if (!output.contains("MODULE_OK")) return Outcome.FAILED
        Store.get(context).setMark(Store.MARK_SYSTEM_APP_PENDING, System.currentTimeMillis())
        return Outcome.RESTART_NEEDED
    }

    private fun systemAppModule(context: Context): List<String> {
        val apk = context.applicationInfo.sourceDir
        val pkg = context.packageName
        val prop = "id=$MODULE_ID\\nname=CallGuard system app\\nversion=1.0\\nversionCode=1\\nauthor=CallGuard\\n" +
            "description=Makes CallGuard a system app so Android 10 and 11 let it see the operator label on incoming calls."
        val xml = "<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\"?>\\n<permissions>\\n" +
            "    <privapp-permissions package=\\\"$pkg\\\">\\n" +
            "        <permission name=\\\"android.permission.CONTROL_INCALL_EXPERIENCE\\\"/>\\n" +
            "    </privapp-permissions>\\n</permissions>\\n"
        return listOf(
            "mkdir -p $APP_DIR $PERMISSIONS_DIR",
            "cp -f '$apk' $APP_DIR/CallGuard.apk",
            "printf \"$prop\\n\" > $MODULE_DIR/module.prop",
            "printf \"$xml\" > $PERMISSIONS_DIR/privapp-permissions-$pkg.xml",
            "chmod 755 $MODULE_DIR $MODULE_DIR/system $MODULE_DIR/system/priv-app $APP_DIR $MODULE_DIR/system/etc $PERMISSIONS_DIR",
            "chmod 644 $APP_DIR/CallGuard.apk $PERMISSIONS_DIR/privapp-permissions-$pkg.xml $MODULE_DIR/module.prop",
        )
    }

    /** Process.waitFor with a timeout exists only from Android 8, so Android 7 uses a watchdog thread. */
    private fun waitFor(process: Process): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        val timedOut = AtomicBoolean(false)
        val watchdog = Thread {
            try {
                Thread.sleep(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS))
                timedOut.set(true)
                process.destroy()
            } catch (_: InterruptedException) {
            }
        }.apply { start() }
        process.waitFor()
        watchdog.interrupt()
        return !timedOut.get()
    }

    private fun run(vararg commands: String): String {
        val process = ProcessBuilder("su").redirectErrorStream(true).start()
        process.outputStream.bufferedWriter().use { writer ->
            commands.forEach { writer.write(it); writer.write("\n") }
            writer.write("exit\n")
        }
        val output = StringBuilder()
        val reader = Thread { output.append(process.inputStream.bufferedReader().readText()) }.apply { start() }
        if (!waitFor(process)) {
            process.destroy()
            return ""
        }
        reader.join(2_000)
        Log.i(CnapInCallService.TAG, "root exit=${process.exitValue()}")
        return output.toString()
    }
}
