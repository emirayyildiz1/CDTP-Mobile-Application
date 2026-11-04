package com.cdtp_project.first.telemetry

/** Bir satırın ayrıştırma sonucu. Hata durumunda istisna fırlatılmaz. */
sealed interface ParseResult {
    data class Success(val sample: TelemetrySample) : ParseResult
    data class Failure(val reason: Reason, val line: String) : ParseResult

    enum class Reason {
        EMPTY,
        WRONG_FIELD_COUNT,
        INVALID_NUMBER,
        OUT_OF_RANGE,
    }
}

/**
 * Telemetri satırını [TelemetrySample]'a çeviren saf fonksiyon.
 * Bozuk, eksik veya aralık dışı satırlar [ParseResult.Failure] döner; çağıran taraf
 * satırı atlayıp hata sayacını artırır.
 */
object TelemetryParser {

    private const val FIELD_COUNT = 4
    private val BATTERY_RANGE = 0..100

    /** Fiziksel olarak anlamlı eğim aralığı (robot yatay düzleme göre). */
    private val TILT_RANGE = -90.0..90.0

    private val UNSIGNED_INT = Regex("""\d+""")
    private val DECIMAL = Regex("""[+-]?\d+(\.\d+)?""")

    fun parse(rawLine: String): ParseResult {
        // SPP akışında Windows tarafından gelebilecek "\r" ve boşlukları temizle.
        val line = rawLine.trim()
        if (line.isEmpty()) return ParseResult.Failure(ParseResult.Reason.EMPTY, rawLine)

        val fields = line.split(',').map { it.trim() }
        if (fields.size != FIELD_COUNT || fields.any { it.isEmpty() }) {
            return ParseResult.Failure(ParseResult.Reason.WRONG_FIELD_COUNT, rawLine)
        }

        val (seqStr, timeStr, batteryStr, tiltStr) = fields
        if (!UNSIGNED_INT.matches(seqStr) ||
            !UNSIGNED_INT.matches(timeStr) ||
            !UNSIGNED_INT.matches(batteryStr) ||
            !DECIMAL.matches(tiltStr)
        ) {
            return ParseResult.Failure(ParseResult.Reason.INVALID_NUMBER, rawLine)
        }

        // Regex'ten geçen ama Long'a sığmayan çok uzun sayılar da geçersiz sayılır.
        val seq = seqStr.toLongOrNull()
        val timeMs = timeStr.toLongOrNull()
        val battery = batteryStr.toIntOrNull()
        val tilt = tiltStr.toDoubleOrNull()
        if (seq == null || timeMs == null || battery == null || tilt == null || !tilt.isFinite()) {
            return ParseResult.Failure(ParseResult.Reason.INVALID_NUMBER, rawLine)
        }

        if (battery !in BATTERY_RANGE || tilt !in TILT_RANGE) {
            return ParseResult.Failure(ParseResult.Reason.OUT_OF_RANGE, rawLine)
        }

        return ParseResult.Success(TelemetrySample(seq, timeMs, battery, tilt))
    }
}
