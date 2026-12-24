package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
import kotlin.math.abs

/** `seq,t_ms,battery_pct,tilt_deg` satırını çözen saf fonksiyon. İstisna fırlatmaz. */
class RobotTelemetryParser(private val config: RobotBleConfig = AppConfig.robotBle) {

    /** @return bildirim bozuksa `null`. */
    fun parse(payload: String, receivedAtElapsedMs: Long): RobotTelemetry? {
        val text = payload.trimEnd('\r', '\n')
        if (text.length > config.maxLineLength) return null
        val fields = text.split(',')
        if (fields.size != FIELD_COUNT) return null

        val seq = fields[0].toInteger()?.takeIf { it >= 0 } ?: return null
        val tMs = fields[1].toInteger()?.takeIf { it >= 0 } ?: return null
        val pct = fields[2].toInteger()
            ?.takeIf { it >= config.batteryPctRange.first && it <= config.batteryPctRange.last } ?: return null
        val tilt = fields[3].toDecimal()?.takeIf { abs(it) <= config.maxAbsTiltDeg } ?: return null
        return RobotTelemetry(seq, tMs, pct.toInt(), tilt, receivedAtElapsedMs)
    }

    private companion object {
        const val FIELD_COUNT = 4

        // Yalnız düz gösterim: NaN, 1e3, .5, 1.5f reddedilir.
        val INTEGER = Regex("""[+-]?[0-9]+""")
        val DECIMAL = Regex("""[+-]?[0-9]+(\.[0-9]+)?""")

        fun String.toInteger(): Long? = if (INTEGER.matches(this)) toLongOrNull() else null
        fun String.toDecimal(): Float? = if (DECIMAL.matches(this)) toFloatOrNull() else null
    }
}
