package com.cdtp_project.first.telemetry

/**
 * Telemetri protokolünün değerleri (prompt.txt bölüm 4).
 * Robotun satır biçimi: `seq,t_ms[,battery_pct],command`; eğimli biçim
 * `seq,t_ms,battery_pct,tilt_deg[,battery_mv]` de kabul edilir.
 * UUID'ler ve satır biçimi robotun ESP32 yazılımıyla (`app/esp_kodu.txt`) aynı olmalıdır.
 */
data class ProtocolConfig(
    /** Robotun BLE servisi (`SERVICE_UUID`). Bunu yayınlayan cihaz listede öne alınır. */
    val bleServiceUuid: String = "4fafc201-1fb5-459e-8fcc-c5c9c331914b",
    /** Robotun satırları notify ile gönderdiği karakteristik (`TELEMETRY_CHAR_UUID`). */
    val bleTelemetryUuid: String = "1c95d5e3-d8f7-413a-bf3d-7a2e5d7be87e",
    /** İstenen MTU. Varsayılan MTU'da bildirim 20 baytta kesilir; satır bundan uzun olabilir. */
    val bleMtu: Int = 247,
    val scanDurationMs: Long = 10_000,
    /** Bağlanma ve abonelik bu sürede bitmezse deneme başarısız sayılır. */
    val connectTimeoutMs: Long = 15_000,
    /** Yeniden bağlanma beklemeleri; son değer sonraki denemelerde sabit kalır (bölüm 6). */
    val reconnectDelaysMs: List<Long> = listOf(500, 1_000, 2_000),
    /** Bu uzunluğu aşan satır bozuktur; tampon temizlenir. */
    val maxLineLength: Int = 128,
    val fieldSeparator: Char = ',',
    /** Komutlu satırın alan sayısı; pil göndermeyen robotta 3 (seq, t_ms, command). */
    val commandFields: IntRange = 3..4,
    /** Eğimli satırda zorunlu alan sayısı (seq, t_ms, battery_pct, tilt_deg). */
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
