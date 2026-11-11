package com.cdtp_project.first.telemetry

/**
 * Robottan gelen, çözümlenmiş tek telemetri satırı.
 *
 * @property seq robotun satır sırası; her satırda 1 artar.
 * @property robotTimeMs robotun açılışından beri geçen süre (`t_ms`).
 * @property batteryPct pil düzeyi, 0–100.
 * @property tiltDeg eğim açısı, derece, işaretli.
 * @property batteryMv pil gerilimi, mV; robot göndermediyse `null`.
 * @property receivedAtElapsedMs satırın telefona geliş anı (`SystemClock.elapsedRealtime`).
 *   Tüm süre ölçümleri bu monotonik saate dayanır; robot saati yalnız bilgi içindir.
 */
data class TelemetrySample(
    val seq: Long,
    val robotTimeMs: Long,
    val batteryPct: Int,
    val tiltDeg: Float,
    val batteryMv: Int?,
    val receivedAtElapsedMs: Long,
)
