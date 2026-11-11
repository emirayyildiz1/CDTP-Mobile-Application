package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig

/** Bir satırın çözümleme sonucu. Bozuk satır istisna değil, sıradan bir sonuçtur. */
sealed interface ParseResult {
    data class Ok(val sample: TelemetrySample) : ParseResult

    /** @property line satırın kendisi; olay kaydına `MALFORMED_LINE` olarak bununla yazılır. */
    data class Malformed(val line: String, val reason: MalformedReason) : ParseResult
}

enum class MalformedReason {
    /** Satır boş (yalnız satır sonu karakterleri). */
    EMPTY,

    /** Satır en çok uzunluğu aşıyor. */
    TOO_LONG,

    /** Alan sayısı 4 veya 5 değil. */
    FIELD_COUNT,

    /** Bir alan protokoldeki sayı biçimine uymuyor. */
    NOT_A_NUMBER,

    /** Sayı geçerli ama izin verilen aralığın dışında. */
    OUT_OF_RANGE,
}

/**
 * Telemetri satırını [TelemetrySample]'a çeviren saf fonksiyon (prompt.txt bölüm 4).
 * Hiçbir girdi için istisna fırlatmaz. Satırlar arası durum (seq boşluğu, ROBOT_RESTART)
 * burada değil, LinkMonitor'da izlenir.
 */
class TelemetryParser(private val config: ProtocolConfig = AppConfig.protocol) {

    fun parse(line: String, receivedAtElapsedMs: Long): ParseResult {
        val text = line.filterNot { it == '\r' || it == '\n' }
        fun bad(reason: MalformedReason) = ParseResult.Malformed(line, reason)

        if (text.isEmpty()) return bad(MalformedReason.EMPTY)
        if (text.length > config.maxLineLength) return bad(MalformedReason.TOO_LONG)

        val fields = text.split(config.fieldSeparator)
        if (fields.size !in config.requiredFields..config.maxFields) {
            return bad(MalformedReason.FIELD_COUNT)
        }

        val seq = fields[0].toProtocolLong() ?: return bad(MalformedReason.NOT_A_NUMBER)
        val tMs = fields[1].toProtocolLong() ?: return bad(MalformedReason.NOT_A_NUMBER)
        val pct = fields[2].toProtocolLong() ?: return bad(MalformedReason.NOT_A_NUMBER)
        val tilt = fields[3].toProtocolDecimal() ?: return bad(MalformedReason.NOT_A_NUMBER)
        val mv = if (fields.size == 5) {
            fields[4].toProtocolLong() ?: return bad(MalformedReason.NOT_A_NUMBER)
        } else {
            null
        }

        if (seq < 0 || tMs < 0) return bad(MalformedReason.OUT_OF_RANGE)
        if (pct !in config.batteryPctRange.first.toLong()..config.batteryPctRange.last.toLong()) {
            return bad(MalformedReason.OUT_OF_RANGE)
        }
        if (kotlin.math.abs(tilt) > config.maxAbsTiltDeg) return bad(MalformedReason.OUT_OF_RANGE)
        if (mv != null && mv !in Int.MIN_VALUE..Int.MAX_VALUE) return bad(MalformedReason.OUT_OF_RANGE)

        return ParseResult.Ok(
            TelemetrySample(
                seq = seq,
                robotTimeMs = tMs,
                batteryPct = pct.toInt(),
                tiltDeg = tilt,
                batteryMv = mv?.toInt(),
                receivedAtElapsedMs = receivedAtElapsedMs,
            ),
        )
    }

    private companion object {
        // Yalnız düz ondalık gösterim: NaN, Infinity, 1e3, 1.5f, .5 gibi biçimler reddedilir.
        val INTEGER = Regex("""[+-]?\d+""")
        val DECIMAL = Regex("""[+-]?\d+(\.\d+)?""")

        fun String.toProtocolLong(): Long? = if (INTEGER.matches(this)) toLongOrNull() else null

        fun String.toProtocolDecimal(): Float? =
            if (DECIMAL.matches(this)) toFloatOrNull()?.takeIf { it.isFinite() } else null
    }
}
