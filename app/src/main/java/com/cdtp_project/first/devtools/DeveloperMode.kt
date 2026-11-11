package com.cdtp_project.first.devtools

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Geliştirici modunun kilidi. Ayarlar'daki sürüm satırına [requiredTaps] kez dokunulunca açılır.
 * Yalnız ana thread'den çağrılır.
 */
class DeveloperMode(private val requiredTaps: Int) {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var taps = 0

    /** @return bu dokunuş kilidi açtıysa `true`. */
    fun onVersionTapped(): Boolean {
        if (_enabled.value) return false
        taps++
        if (taps < requiredTaps) return false
        _enabled.value = true
        return true
    }
}
