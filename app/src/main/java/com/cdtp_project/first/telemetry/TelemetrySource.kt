package com.cdtp_project.first.telemetry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Telemetri kaynağının bağlantı durumu (prompt.txt bölüm 5.3). */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    data class Reconnecting(val attempt: Int) : ConnectionState
}

/**
 * Gelen her satır, çözümleme sonucuyla birlikte. Bozuk satırlar da buradan akar ki LinkMonitor
 * (adım 4) sayabilsin, kayıt (adım 8) `MALFORMED_LINE` olarak yazabilsin ve Geliştirici ekranı
 * ham satır günlüğünü gösterebilsin.
 *
 * @property atElapsedMs telefonun geliş anı (`SystemClock.elapsedRealtime`).
 */
data class ReceivedLine(val text: String, val atElapsedMs: Long, val result: ParseResult)

/**
 * Telemetri kaynağı. Uygulamanın geri kalanı hangi kaynağın (sahte / Bluetooth) bağlı
 * olduğunu bilmez. Kaynak robota hiçbir şey göndermez (tek yönlü bağlantı, G-15).
 *
 * Varsayım: bölüm 5.3'teki arayüze [lines] eklendi; [samples] onun geçerli satırlarıdır.
 */
interface TelemetrySource {
    val lines: Flow<ReceivedLine>
    val samples: Flow<TelemetrySample>
    val connection: StateFlow<ConnectionState>
    suspend fun start()
    suspend fun stop()
}
