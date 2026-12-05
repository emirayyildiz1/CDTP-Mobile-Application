package com.cdtp_project.first.vision.logic

import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState
import com.cdtp_project.first.vision.VisionConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hareket durumu ve yön (rapor 3.1). Süzülmüş hız ve açısal hızdan:
 * açısal hız eşiği aşarsa DÖNÜYOR (sola/sağa), yoksa hız eşiği aşarsa HAREKET (ileri/geri,
 * hızın robotun ön yönüne göre işareti), yoksa DURUYOR. Yeni durum [VisionConfig.stateHoldMs]
 * boyunca sürerse ilan edilir; titreme önlenir, değişim yine 1 s içinde bildirilir.
 * Toparlanma kameradan değil telemetriden çıkarılır (uygulamanın bölüm 7'si).
 */
class MotionClassifier(private val cfg: VisionConfig) {
    data class Output(val motion: MotionState, val direction: Direction?)

    private var current: Output? = null
    private var candidate: Output? = null
    private var candidateSinceMs = 0L

    fun reset() {
        current = null; candidate = null
    }

    fun step(atMs: Long, track: TrackState?): Output? {
        if (track == null) {
            reset()
            return null
        }
        val raw = classify(track)
        val cur = current
        if (cur == null) {
            current = raw
            return raw
        }
        if (raw == cur) {
            candidate = null
            return cur
        }
        if (raw != candidate) {
            candidate = raw
            candidateSinceMs = atMs
        }
        if (atMs - candidateSinceMs >= cfg.stateHoldMs) {
            current = raw
            candidate = null
        }
        return current
    }

    fun classify(t: TrackState): Output {
        if (abs(t.turnRateDegS) > cfg.turnRateDegS) {
            return Output(MotionState.TURNING, if (t.turnRateDegS > 0) Direction.LEFT else Direction.RIGHT)
        }
        if (t.speedCmS > cfg.moveSpeedCmS) {
            val h = Math.toRadians(t.headingDeg)
            val along = t.vxCmS * cos(h) + t.vyCmS * sin(h)
            return Output(MotionState.MOVING, if (along >= 0) Direction.FORWARD else Direction.BACKWARD)
        }
        return Output(MotionState.STATIC, null)
    }
}
