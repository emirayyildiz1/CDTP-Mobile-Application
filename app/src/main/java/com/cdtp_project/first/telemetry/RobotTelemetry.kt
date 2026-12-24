package com.cdtp_project.first.telemetry

/**
 * Robottan gelen, çözümlenmiş tek bildirim.
 *
 * @property receivedAtElapsedMs telefona geliş anı (`SystemClock.elapsedRealtime`).
 */
data class RobotTelemetry(
    val seq: Long,
    val robotTimeMs: Long,
    val batteryPct: Int,
    val tiltDeg: Float,
    val receivedAtElapsedMs: Long,
)
