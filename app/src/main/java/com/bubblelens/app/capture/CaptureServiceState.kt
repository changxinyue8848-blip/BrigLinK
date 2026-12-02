package com.bubblelens.app.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object CaptureServiceState {
    private val mutableRunning = MutableStateFlow(false)
    val running = mutableRunning.asStateFlow()

    fun setRunning(value: Boolean) {
        mutableRunning.value = value
    }
}
