package com.spamcallsblocker

import android.content.pm.PackageManager
import com.spamcallsblocker.ShizukuAccess.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import rikka.shizuku.Shizuku

class ShizukuAccessTest {
    private class FakeClient(
        var running: Boolean = true,
        var permission: Int = PackageManager.PERMISSION_DENIED,
        var onCheckPermission: (() -> Int)? = null,
        var onRequestPermission: ((Int) -> Unit)? = null,
        var grantOutcome: Outcome = Outcome.GRANTED,
    ) : ShizukuAccess.Client {
        val listeners = mutableListOf<Shizuku.OnRequestPermissionResultListener>()

        override fun isRunning(): Boolean = running

        override fun checkSelfPermission(): Int = onCheckPermission?.invoke() ?: permission

        override fun addRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener) {
            listeners += listener
        }

        override fun removeRequestPermissionResultListener(listener: Shizuku.OnRequestPermissionResultListener) {
            listeners.remove(listener)
        }

        override fun requestPermission(requestCode: Int) {
            onRequestPermission?.invoke(requestCode)
        }

        override fun grantInBackground(onDone: (Outcome) -> Unit) {
            onDone(grantOutcome)
        }
    }

    @Test
    fun returnsNotRunningWithoutCrashWhenBinderDropsBeforeCheckSelfPermission() {
        val client = FakeClient(running = true)
        client.onCheckPermission = {
            client.running = false
            throw IllegalStateException("binder haven't been received")
        }
        var outcome: Outcome? = null
        ShizukuAccess.grantCallAccess(client) { outcome = it }
        assertEquals(Outcome.NOT_RUNNING, outcome)
        assertTrue(client.listeners.isEmpty())
    }

    @Test
    fun returnsNotRunningAndCleansListenerWhenBinderDropsDuringRequestPermission() {
        val client = FakeClient(running = true)
        client.onRequestPermission = {
            client.running = false
            throw IllegalStateException("binder haven't been received")
        }
        var outcome: Outcome? = null
        ShizukuAccess.grantCallAccess(client) { outcome = it }
        assertEquals(Outcome.NOT_RUNNING, outcome)
        assertTrue(client.listeners.isEmpty())
    }

    @Test
    fun returnsFailedAndCleansListenerWhenRequestPermissionThrowsWhileRunning() {
        val client = FakeClient(running = true)
        client.onRequestPermission = {
            throw RuntimeException("DeadObjectException")
        }
        var outcome: Outcome? = null
        ShizukuAccess.grantCallAccess(client) { outcome = it }
        assertEquals(Outcome.FAILED, outcome)
        assertTrue(client.listeners.isEmpty())
    }

    @Test
    fun returnsDeniedAndCleansListenerWhenUserRejectsPermission() {
        val client = FakeClient(running = true)
        client.onRequestPermission = { code ->
            client.listeners.toList().forEach { it.onRequestPermissionResult(code, PackageManager.PERMISSION_DENIED) }
        }
        var outcome: Outcome? = null
        ShizukuAccess.grantCallAccess(client) { outcome = it }
        assertEquals(Outcome.DENIED, outcome)
        assertTrue(client.listeners.isEmpty())
    }

    @Test
    fun grantsAccessDirectlyWhenPermissionAlreadyGranted() {
        val client = FakeClient(running = true, permission = PackageManager.PERMISSION_GRANTED)
        var outcome: Outcome? = null
        ShizukuAccess.grantCallAccess(client) { outcome = it }
        assertEquals(Outcome.GRANTED, outcome)
        assertTrue(client.listeners.isEmpty())
    }
}
