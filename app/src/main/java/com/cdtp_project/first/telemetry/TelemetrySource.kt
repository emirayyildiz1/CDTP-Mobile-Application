package com.cdtp_project.first.telemetry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Telemetri kaynağına bağlantının durumu. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
}

/**
 * Robottan telemetri veren kaynak. Uygulamanın geri kalanı hangi gerçeklemenin
 * (sahte / Bluetooth) bağlı olduğunu bilmez.
 */
interface TelemetrySource {
    val connectionState: StateFlow<ConnectionState>

    /**
     * Soğuk akış: toplandığı sürece bağlantı açık tutulur, toplama bitince kapanır.
     * Yalnızca geçerli örnekler gelir; bozuk satırlar [parseErrorCount]'u artırır.
     */
    val samples: Flow<TelemetrySample>

    /** Ayrıştırılamayan (atlanan) satır sayısı. */
    val parseErrorCount: StateFlow<Long>
}
