package com.cdtp_project.first.telemetry

/**
 * Robottan gelen tek bir telemetri satırı.
 * Protokol: `seq,t_ms,battery_pct,tilt_deg`
 */
data class TelemetrySample(
    /** Her satırda 1 artan sayaç (kayıp satır tespiti için). */
    val seq: Long,
    /** Robotun açılışından beri geçen süre (ms). */
    val robotTimeMs: Long,
    /** Pil düzeyi, 0–100. */
    val batteryPct: Int,
    /** Eğim açısı, derece. */
    val tiltDeg: Double,
)
