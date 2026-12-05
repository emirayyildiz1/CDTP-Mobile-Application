package com.cdtp_project.first.vision.logic

import com.cdtp_project.first.vision.VisionConfig
import com.cdtp_project.first.vision.geom.wrapDeg
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Tek eksenli sabit hızlı Kalman süzgeci: durum (konum, hız).
 * Süreç gürültüsü beyaz ivme modeliyle (σ_a) verilir.
 */
class AxisKalman(private val accelNoise: Double, private val measNoise: Double) {
    var x = 0.0; private set
    var v = 0.0; private set
    private var p00 = 0.0
    private var p01 = 0.0
    private var p11 = 0.0

    fun reset(z: Double) {
        x = z; v = 0.0
        p00 = measNoise * measNoise; p01 = 0.0; p11 = 100.0 * 100.0
    }

    fun predict(dt: Double) {
        if (dt <= 0) return
        x += v * dt
        val q = accelNoise * accelNoise
        val n00 = p00 + dt * (2 * p01 + dt * p11) + q * dt * dt * dt * dt / 4
        val n01 = p01 + dt * p11 + q * dt * dt * dt / 2
        val n11 = p11 + q * dt * dt
        p00 = n00; p01 = n01; p11 = n11
    }

    fun update(z: Double) {
        val s = p00 + measNoise * measNoise
        val k0 = p00 / s
        val k1 = p01 / s
        val y = z - x
        x += k0 * y
        v += k1 * y
        val n00 = (1 - k0) * p00
        val n01 = (1 - k0) * p01
        val n11 = p11 - k1 * p01
        p00 = n00; p01 = n01; p11 = n11
    }
}

/** İz takibinin bir karedeki çıktısı (cm, derece, cm/s, °/s). */
data class TrackState(
    val xCm: Double,
    val yCm: Double,
    val headingDeg: Double,
    /** Sarılmamış yön: art arda dönüşlerde 180°'yi aşabilir. */
    val headingUnwrappedDeg: Double,
    val vxCmS: Double,
    val vyCmS: Double,
    val turnRateDegS: Double,
    /** Bu karede ölçüm kullanıldı mı (değilse tahmin). */
    val measured: Boolean,
    /** Son kabul edilen ölçümden beri geçen süre. */
    val sinceMeasurementMs: Long,
) {
    val speedCmS get() = hypot(vxCmS, vyCmS)
}

/** Ölçüm kararı (kayıt için). */
enum class MeasurementOutcome { NONE, ACCEPTED, REJECTED_JUMP, RESET }

/**
 * Robot izi (rapor 2.3): ölçüm geldiğinde süzgeç günceller; marker görünmezse konum son konum ve
 * hızdan en çok [VisionConfig.maxPredictionMs] boyunca tahmin edilir, sonra iz "kayıp" olur.
 * Tahminden [VisionConfig.jumpGateCm] / [VisionConfig.jumpGateDeg]'den uzak ölçüm sıçrama sayılıp
 * atlanır (ör. marker yarım kapanınca çıkan yanlış poz); art arda gelirse iz oradan yeniden başlar.
 */
class RobotTracker(private val cfg: VisionConfig) {
    private val kx = AxisKalman(cfg.accelNoiseCmS2, cfg.positionNoiseCm)
    private val ky = AxisKalman(cfg.accelNoiseCmS2, cfg.positionNoiseCm)
    private val kh = AxisKalman(cfg.angularAccelNoiseDegS2, cfg.headingNoiseDeg)
    private var lastMs: Long? = null
    private var lastMeasMs: Long? = null
    private var rejected = 0
    var lastOutcome = MeasurementOutcome.NONE; private set

    fun reset() {
        lastMs = null; lastMeasMs = null; rejected = 0
    }

    /**
     * Bir kare işler. [meas] ölçülen (x cm, y cm, yön derece) ya da `null`.
     * Dönen değer: iz durumu, ya da iz hiç başlamadıysa / kayıpsa `null`.
     */
    fun step(atMs: Long, meas: Triple<Double, Double, Double>?): TrackState? {
        lastOutcome = MeasurementOutcome.NONE
        val prev = lastMs
        if (prev == null) {
            if (meas == null) return null
            init(meas, atMs)
            lastOutcome = MeasurementOutcome.RESET
            return state(atMs, measured = true)
        }
        val dt = (atMs - prev).coerceAtLeast(0) / 1000.0
        val lost = lastMeasMs == null || atMs - lastMeasMs!! > cfg.maxPredictionMs
        if (lost) {
            // Kayıptan sonra ilk ölçüm: eski hız geçersiz, iz yeniden başlar.
            if (meas == null) { lastMs = atMs; return null }
            init(meas, atMs)
            lastOutcome = MeasurementOutcome.RESET
            return state(atMs, measured = true)
        }
        kx.predict(dt); ky.predict(dt); kh.predict(dt)
        lastMs = atMs
        if (meas != null) {
            val zh = kh.x + wrapDeg(meas.third - kh.x)
            val jump = hypot(meas.first - kx.x, meas.second - ky.x) > cfg.jumpGateCm ||
                abs(zh - kh.x) > cfg.jumpGateDeg
            if (!jump) {
                kx.update(meas.first); ky.update(meas.second); kh.update(zh)
                lastMeasMs = atMs; rejected = 0
                lastOutcome = MeasurementOutcome.ACCEPTED
                return state(atMs, measured = true)
            }
            rejected++
            lastOutcome = MeasurementOutcome.REJECTED_JUMP
            if (rejected >= cfg.jumpResetFrames) {
                init(meas, atMs)
                lastOutcome = MeasurementOutcome.RESET
                return state(atMs, measured = true)
            }
        }
        return state(atMs, measured = false)
    }

    private fun init(meas: Triple<Double, Double, Double>, atMs: Long) {
        kx.reset(meas.first); ky.reset(meas.second); kh.reset(meas.third)
        lastMs = atMs; lastMeasMs = atMs; rejected = 0
    }

    private fun state(atMs: Long, measured: Boolean) = TrackState(
        xCm = kx.x, yCm = ky.x,
        headingDeg = wrapDeg(kh.x), headingUnwrappedDeg = kh.x,
        vxCmS = kx.v, vyCmS = ky.v, turnRateDegS = kh.v,
        measured = measured,
        sinceMeasurementMs = atMs - (lastMeasMs ?: atMs),
    )
}
