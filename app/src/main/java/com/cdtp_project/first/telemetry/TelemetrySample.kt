package com.cdtp_project.first.telemetry

/** Robotun uyguladığı eldiven komutu. Yalnız gösterilir; uygulama komut göndermez (G-15). */
enum class RobotCommand(val code: String) {
    FORWARD("F"),
    BACKWARD("B"),
    LEFT("L"),
    RIGHT("R"),
    STOP("S"),
}

/**
 * Robottan gelen, çözümlenmiş tek telemetri satırı.
 *
 * @property seq robotun satır sırası; her satırda 1 artar.
 * @property robotTimeMs robotun açılışından beri geçen süre (`t_ms`).
 * @property batteryPct pil düzeyi, 0–100; ondalıklı gelirse tam sayıya yuvarlanır; robot
 *   göndermediyse `null`.
 * @property tiltDeg eğim açısı, derece, işaretli; robot göndermediyse `null`.
 * @property batteryMv pil gerilimi, mV; robot göndermediyse `null`.
 * @property command robotun o anki komutu; robot göndermediyse `null`.
 * @property receivedAtElapsedMs satırın telefona geliş anı (`SystemClock.elapsedRealtime`).
 *   Tüm süre ölçümleri bu monotonik saate dayanır; robot saati yalnız bilgi içindir.
 */
data class TelemetrySample(
    val seq: Long,
    val robotTimeMs: Long,
    val batteryPct: Int?,
    val tiltDeg: Float?,
    val batteryMv: Int?,
    val receivedAtElapsedMs: Long,
    val command: RobotCommand? = null,
)
