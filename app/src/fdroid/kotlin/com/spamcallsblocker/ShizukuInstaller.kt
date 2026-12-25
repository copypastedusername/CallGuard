package com.spamcallsblocker

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object ShizukuInstaller {
    const val enabled = false

    sealed interface State {
        data object Idle : State
        data object NeedsPermission : State
        data object Checking : State
        data class Downloading(val tag: String, val percent: Int) : State
        data object Installing : State
        data class Failed(@StringRes val message: Int) : State
    }

    val state: StateFlow<State> = MutableStateFlow(State.Idle)

    fun downloadAndInstall(context: Context) = Unit

    fun onResume(context: Context) = Unit
}
