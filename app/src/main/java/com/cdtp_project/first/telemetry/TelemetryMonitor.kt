package com.cdtp_project.first.telemetry

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Bir [TelemetrySource]'u toplar; son örneği ve bağlantı istatistiklerini yayınlar.
 * Watchdog her [checkIntervalMs]'de bir çalışır, böylece kopma yeni satır gelmeden görünür.
 */
class TelemetryMonitor(
    private val source: TelemetrySource,
    private val clock: MonotonicClock = SystemMonotonicClock,
    gapThresholdMs: Long = ConnectionMonitor.DEFAULT_GAP_THRESHOLD_MS,
    private val checkIntervalMs: Long = 100L,
) {
    private val monitor = ConnectionMonitor(gapThresholdMs)

    private val _latestSample = MutableStateFlow<TelemetrySample?>(null)
    val latestSample: StateFlow<TelemetrySample?> = _latestSample.asStateFlow()

    private val _stats = MutableStateFlow(ConnectionStats())
    val stats: StateFlow<ConnectionStats> = _stats.asStateFlow()

    /** Kaynak akışı bitene ya da çağıran iptal edene kadar askıda kalır. */
    suspend fun run() = coroutineScope {
        val watchdog = launch {
            while (true) {
                delay(checkIntervalMs)
                monitor.check(clock.nowMs())
                _stats.value = monitor.stats
            }
        }
        try {
            source.samples.collect { sample ->
                monitor.onSample(sample.seq, clock.nowMs())
                _latestSample.value = sample
                _stats.value = monitor.stats
            }
        } finally {
            watchdog.cancel()
        }
    }
}
