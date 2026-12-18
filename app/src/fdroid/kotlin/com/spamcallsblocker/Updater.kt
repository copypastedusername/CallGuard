package com.spamcallsblocker

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Release(val tag: String, val apkUrl: String, val sha256: String, val size: Long)

object Updater {
    const val enabled = false

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val percent: Int) : State
        data class Failed(@StringRes val message: Int, val release: Release? = null) : State
    }

    val state: StateFlow<State> = MutableStateFlow(State.Idle)

    fun check(context: Context, force: Boolean) = Unit

    fun install(context: Context, release: Release) = Unit
}
