package com.spamcallsblocker.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import com.spamcallsblocker.ProtectionTileService
import com.spamcallsblocker.R

object QuickTile {
    val canRequest: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun request(context: Context) {
        if (!canRequest) return
        val manager = context.getSystemService(StatusBarManager::class.java)
        manager.requestAddTileService(
            ComponentName(context, ProtectionTileService::class.java),
            context.getString(R.string.tile_label),
            Icon.createWithResource(context, R.drawable.ic_status_shield),
            context.mainExecutor,
        ) { result ->
            val text = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> context.getString(R.string.tile_added)
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> context.getString(R.string.tile_already_added)
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
                else -> context.getString(R.string.tile_add_failed)
            }
            text?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        }
    }
}
