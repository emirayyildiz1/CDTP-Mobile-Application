package com.cdtp_project.first.telemetry

/**
 * Telemetri protokolünün değerleri (prompt.txt bölüm 4, taslak).
 * Satır biçimi: `seq,t_ms,battery_pct,tilt_deg[,battery_mv]`.
 */
data class ProtocolConfig(
    /** Klasik Bluetooth SPP (RFCOMM) servis UUID'si. */
    val sppUuid: String = "00001101-0000-1000-8000-00805F9B34FB",
    /** Bu uzunluğu aşan satır bozuktur; tampon temizlenir. */
    val maxLineLength: Int = 128,
    val fieldSeparator: Char = ',',
    /** Zorunlu alan sayısı (seq, t_ms, battery_pct, tilt_deg). */
    val requiredFields: Int = 4,
    /** İsteğe bağlı battery_mv ile en çok alan sayısı. */
    val maxFields: Int = 5,
    val batteryPctRange: IntRange = 0..100,
    /** |tilt_deg| bu değeri aşarsa satır bozuktur. */
    val maxAbsTiltDeg: Float = 90f,
    /** Robotun satır gönderme aralığı (1 Hz). */
    val nominalIntervalMs: Long = 1_000,
    /** Bu süreyi aşan veri boşluğu kopmadır (bölüm 1, 5.3). */
    val linkGapThresholdMs: Long = 2_000,
)
