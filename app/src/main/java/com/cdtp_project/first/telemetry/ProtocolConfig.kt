package com.cdtp_project.first.telemetry

/**
 * Telemetri protokolünün değerleri (prompt.txt bölüm 4, taslak).
 * Satır biçimi: `seq,t_ms,battery_pct,tilt_deg[,battery_mv]`.
 * UUID'ler ve satır biçimi robotun ESP32 yazılımıyla aynı olmalıdır.
 */
data class ProtocolConfig(
    /** BLE telemetri servisi (Nordic UART Service). Bunu yayınlayan cihaz listede öne alınır. */
    val bleServiceUuid: String = "6e400001-b5a3-f393-e0a9-e50e24dcca9e",
    /** Robotun satırları notify ile gönderdiği karakteristik. */
    val bleTelemetryUuid: String = "6e400003-b5a3-f393-e0a9-e50e24dcca9e",
    /** İstenen MTU. Robot kabul etmese de satırlar parçalardan birleştirilir. */
    val bleMtu: Int = 247,
    val scanDurationMs: Long = 10_000,
    /** Bağlanma ve abonelik bu sürede bitmezse deneme başarısız sayılır. */
    val connectTimeoutMs: Long = 15_000,
    /** Yeniden bağlanma beklemeleri; son değer sonraki denemelerde sabit kalır (bölüm 6). */
    val reconnectDelaysMs: List<Long> = listOf(500, 1_000, 2_000),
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
