package com.example.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * One-shot navigation requests from outside the Compose UI, e.g. a notification
 * tap. [com.example.MainActivity] records the request when it receives an
 * intent; the ViewModel consumes it exactly once and then clears it.
 */
object AppNavRequest {
    const val EXTRA_TARGET = "com.example.nav.TARGET"

    enum class Target { STATISTICS, UPDATE }

    private val _pending = MutableStateFlow<Target?>(null)
    val pending: StateFlow<Target?> = _pending

    fun request(target: Target) {
        _pending.value = target
    }

    fun consume() {
        _pending.value = null
    }
}
