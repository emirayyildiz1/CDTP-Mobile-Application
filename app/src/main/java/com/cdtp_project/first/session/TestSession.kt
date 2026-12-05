package com.cdtp_project.first.session

import com.cdtp_project.first.evaluation.Evaluation
import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.evaluation.Evaluator
import com.cdtp_project.first.evaluation.TaskData
import com.cdtp_project.first.evaluation.TimedTelemetry
import com.cdtp_project.first.evaluation.TimedVision
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.vision.VisionSample
import kotlin.math.abs

/** Test akışı (prompt.txt bölüm 7): BOŞTA → GÖREV SEÇİLDİ → ÇALIŞIYOR → BİTTİ → DEĞERLENDİRİLDİ. */
enum class SessionPhase { IDLE, TASK_SELECTED, RUNNING, FINISHED, EVALUATED }

/**
 * Test oturumu durum makinesi. Saf mantık: saat dışarıdan verilir (monotonik,
 * `SystemClock.elapsedRealtime`). Geçersiz geçişler reddedilir (`false` döner), durum değişmez.
 */
class TestSession(private val cfg: EvaluationConfig) {
    var phase = SessionPhase.IDLE; private set
    var task: TaskType? = null; private set
    var startMs: Long = 0; private set
    var endMs: Long? = null; private set
    var finishedAutomatically = false; private set
    var evaluation: Evaluation? = null; private set

    private val vision = ArrayList<TimedVision>()
    private val telemetry = ArrayList<TimedTelemetry>()
    /** Gelen her satırın (bozuklar dahil) test başına göre anı: kopma hesabı buna dayanır. */
    private val lineTimes = ArrayList<Long>()
    var malformedLines = 0; private set
    val recovery = RecoveryDetector(cfg)

    fun select(t: TaskType): Boolean {
        if (phase == SessionPhase.RUNNING || phase == SessionPhase.FINISHED) return false
        task = t
        phase = SessionPhase.TASK_SELECTED
        return true
    }

    fun start(nowMs: Long): Boolean {
        if (phase != SessionPhase.TASK_SELECTED) return false
        vision.clear(); telemetry.clear(); lineTimes.clear(); malformedLines = 0; recovery.reset()
        startMs = nowMs; endMs = null; evaluation = null; finishedAutomatically = false
        phase = SessionPhase.RUNNING
        return true
    }

    /** Görüntü örneği ekler (yalnız test sürerken, test başından sonraki kareler). */
    fun onVision(s: VisionSample): Boolean {
        if (phase != SessionPhase.RUNNING || s.atElapsedMs < startMs) return false
        vision += TimedVision(s.atElapsedMs - startMs, s)
        return true
    }

    fun onTelemetry(s: TelemetrySample): Boolean {
        if (phase != SessionPhase.RUNNING) return false
        val t = s.receivedAtElapsedMs - startMs
        telemetry += TimedTelemetry(t, s)
        lineTimes += t
        recovery.onTilt(t, s.tiltDeg)
        return true
    }

    /** Bozuk satır: veri gelmiş sayılır (kopma değildir) ama değerlendirmeye girmez. */
    fun onMalformedLine(atElapsedMs: Long): Boolean {
        if (phase != SessionPhase.RUNNING) return false
        lineTimes += atElapsedMs - startMs
        malformedLines++
        return true
    }

    fun elapsedMs(nowMs: Long): Long = when (phase) {
        SessionPhase.RUNNING -> nowMs - startMs
        SessionPhase.FINISHED, SessionPhase.EVALUATED -> (endMs ?: startMs) - startMs
        else -> 0
    }

    fun data(nowMs: Long) = TaskData(task!!, elapsedMs(nowMs), vision.toList(), telemetry.toList())

    /** Görevin otomatik bitiş koşulu sağlandı mı. */
    fun autoEndDue(nowMs: Long): Boolean =
        phase == SessionPhase.RUNNING && Evaluator.autoEndDue(data(nowMs), cfg)

    fun finish(nowMs: Long, automatic: Boolean): Boolean {
        if (phase != SessionPhase.RUNNING) return false
        endMs = nowMs
        finishedAutomatically = automatic
        phase = SessionPhase.FINISHED
        return true
    }

    /** Karar bir kez verilir; sonra değişmez. */
    fun evaluate(): Evaluation? {
        if (phase != SessionPhase.FINISHED) return null
        val e = Evaluator.evaluate(data(endMs!!), cfg)
        evaluation = e
        phase = SessionPhase.EVALUATED
        return e
    }

    val telemetrySamples: List<TimedTelemetry> get() = telemetry
    val lineArrivalTimes: List<Long> get() = lineTimes
}

/**
 * Toparlanma (bölüm 7, telemetriden): |eğim| ≥ tetik eşiği olduktan sonra pencere içinde
 * |eğim| ≤ hedef eşiğe dönüp en az tutma süresi kalırsa "toparlandı". Arada canlı durum
 * "Toparlanma"dır.
 */
class RecoveryDetector(private val cfg: EvaluationConfig) {
    var recovering = false; private set
    var recoveries = 0; private set
    private var triggeredAt: Long? = null
    private var calmSince: Long? = null

    fun reset() {
        recovering = false; recoveries = 0; triggeredAt = null; calmSince = null
    }

    fun onTilt(t: Long, tiltDeg: Float) {
        val a = abs(tiltDeg)
        if (a >= cfg.recoveryTriggerDeg) {
            triggeredAt = t; calmSince = null; recovering = true
            return
        }
        val trig = triggeredAt ?: return
        if (t - trig > cfg.recoveryWindowMs) {
            triggeredAt = null; calmSince = null; recovering = false
            return
        }
        if (a <= cfg.recoveryTargetDeg) {
            val since = calmSince ?: t.also { calmSince = it }
            if (t - since >= cfg.recoveryHoldMs) {
                recoveries++; triggeredAt = null; calmSince = null; recovering = false
            }
        } else calmSince = null
    }
}
