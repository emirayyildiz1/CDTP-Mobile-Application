package com.cdtp_project.first.evaluation

import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.CriterionRow
import com.cdtp_project.first.ui.model.CriterionStatus
import com.cdtp_project.first.ui.model.Verdict
import com.cdtp_project.first.vision.MotionState
import com.cdtp_project.first.vision.PointM
import com.cdtp_project.first.vision.VisionSample
import java.util.Locale
import kotlin.math.abs

/** Test başına göre zamanlanmış görüntü örneği (ms). */
data class TimedVision(val t: Long, val s: VisionSample)

/** Test başına göre zamanlanmış telemetri satırı (ms). */
data class TimedTelemetry(val t: Long, val s: TelemetrySample)

/** Bir testin değerlendirmeye giren bütün verisi. */
data class TaskData(
    val task: TaskType,
    val durationMs: Long,
    val vision: List<TimedVision>,
    val telemetry: List<TimedTelemetry>,
)

/** Değerlendirme sonucu: karar, ölçüt satırları ve raporda kullanılan ölçümler. */
data class Evaluation(
    val verdict: Verdict,
    val criteria: List<CriterionRow>,
    val durationMs: Long,
    val distanceM: Float?,
    val headingChangeDeg: Float?,
    val finalPositionM: PointM?,
    val visionLostFraction: Float,
    val boxDroppedAtMs: Long?,
    val dockedAtMs: Long?,
    val chargeStartAtMs: Long?,
    val maxAbsTiltDeg: Float?,
)

/**
 * Görev bazlı otomatik değerlendirme (prompt.txt bölüm 7; şartname Ö4-3). Saf fonksiyonlar:
 * aynı veri her zaman aynı kararı verir. Her ölçüt ölçülen değeri ve eşiğiyle döner.
 * Veri eksikse ölçüt ÖLÇÜLEMEDİ olur ve karar KALDI'dır; eksik veriyle asla GEÇTİ verilmez.
 */
object Evaluator {

    fun evaluate(d: TaskData, c: EvaluationConfig): Evaluation {
        val m = Metrics(d, c)
        val rows = when (d.task) {
            TaskType.STATIC_BALANCE -> staticBalance(d, c, m)
            TaskType.GUIDE_FORWARD, TaskType.GUIDE_BACKWARD -> guideMove(d, c, m)
            TaskType.GUIDE_RIGHT, TaskType.GUIDE_LEFT -> guideTurn(d, c, m)
            TaskType.CHARGING -> charging(c, m)
            TaskType.INTEGRATED -> integrated(c, m)
        }
        val verdict = if (rows.isNotEmpty() && rows.all { it.status == CriterionStatus.MET }) Verdict.PASSED else Verdict.FAILED
        return Evaluation(
            verdict = verdict, criteria = rows, durationMs = d.durationMs,
            distanceM = m.last?.distanceTravelledM, headingChangeDeg = m.last?.headingChangeDeg,
            finalPositionM = m.lastPosition, visionLostFraction = m.lostFraction,
            boxDroppedAtMs = m.boxDroppedAt, dockedAtMs = m.dockedAt, chargeStartAtMs = m.chargeStartAt,
            maxAbsTiltDeg = m.maxAbsTilt,
        )
    }

    /**
     * Görevin otomatik bitiş koşulu sağlandı mı (bölüm 7). Kullanıcı her zaman "Testi Bitir" ile de
     * bitirebilir.
     */
    fun autoEndDue(d: TaskData, c: EvaluationConfig): Boolean {
        val m = Metrics(d, c)
        return when (d.task) {
            TaskType.STATIC_BALANCE -> d.durationMs >= c.staticBalanceDurationMs
            TaskType.GUIDE_FORWARD, TaskType.GUIDE_BACKWARD ->
                (m.maxDistance ?: 0f) >= c.autoEndMinMoveM && m.trailingStaticMs >= c.stopAfterMoveMs
            TaskType.GUIDE_RIGHT, TaskType.GUIDE_LEFT ->
                (m.maxAbsTurn ?: 0f) >= c.autoEndMinTurnDeg && m.trailingStaticMs >= c.turnSettleStaticMs
            TaskType.CHARGING, TaskType.INTEGRATED -> {
                val dock = m.dockedAt ?: return false
                m.chargeStartAt != null || d.durationMs - dock > c.chargeStartMaxDelayMs + 1_000
            }
        }
    }

    // --- Görevler ----------------------------------------------------------------------------

    private fun staticBalance(d: TaskData, c: EvaluationConfig, m: Metrics): List<CriterionRow> {
        val firstMove = m.firstNonStaticAt(0)
        return listOf(
            CriterionRow(
                "Süre", Formats.seconds(d.durationMs), "≥ ${Formats.seconds(c.staticBalanceDurationMs)}",
                status(d.durationMs >= c.staticBalanceDurationMs),
            ),
            if (!m.visionOk) m.visionMissing("Hareketsiz durma")
            else CriterionRow(
                "Hareketsiz durma",
                firstMove?.let { "hareket (${Formats.seconds(it)})" } ?: "hareket yok",
                "süre boyunca duruyor", status(firstMove == null),
            ),
            tiltRow(c, m),
            m.boxRow(),
        )
    }

    private fun guideMove(d: TaskData, c: EvaluationConfig, m: Metrics): List<CriterionRow> {
        val forward = d.task == TaskType.GUIDE_FORWARD
        val last = m.last
        if (!m.visionOk || last?.distanceTravelledM == null) {
            return listOf(m.visionMissing("Yön"), m.visionMissing("Kat edilen mesafe"), m.visionMissing("Ardından durma"), m.boxRow())
        }
        val progress = last.progressM ?: 0f
        val dist = last.distanceTravelledM
        val moved = d.vision.any { it.s.motion == MotionState.MOVING }
        return listOf(
            CriterionRow(
                "Yön", if (progress >= 0) "İleri" else "Geri", if (forward) "İleri" else "Geri",
                status(moved && (progress >= 0) == forward),
            ),
            CriterionRow(
                "Kat edilen mesafe", Formats.meters(dist),
                "${Formats.meters(c.distanceMinM)} – ${Formats.meters(c.distanceMaxM)}",
                status(dist >= c.distanceMinM - EPS && dist <= c.distanceMaxM + EPS),
            ),
            CriterionRow(
                "Ardından durma", Formats.seconds(m.trailingStaticMs), "≥ ${Formats.seconds(c.stopAfterMoveMs)}",
                status(moved && m.trailingStaticMs >= c.stopAfterMoveMs),
            ),
            m.boxRow(),
        )
    }

    private fun guideTurn(d: TaskData, c: EvaluationConfig, m: Metrics): List<CriterionRow> {
        val right = d.task == TaskType.GUIDE_RIGHT
        val turn = m.last?.headingChangeDeg
        if (!m.visionOk || turn == null) {
            return listOf(m.visionMissing("Dönüş yönü"), m.visionMissing("Dönüş açısı"), m.boxRow())
        }
        // Yön açısı saat yönünün tersine artar: sağa dönüş negatif.
        val lo = c.turnTargetDeg - c.turnToleranceDeg
        val hi = c.turnTargetDeg + c.turnToleranceDeg
        return listOf(
            CriterionRow("Dönüş yönü", if (turn < 0) "Sağ" else "Sol", if (right) "Sağ" else "Sol", status((turn < 0) == right)),
            CriterionRow(
                "Dönüş açısı", "${dec(abs(turn), 0)}°", "${dec(lo, 0)}–${dec(hi, 0)}°",
                status(abs(turn) in lo..hi),
            ),
            m.boxRow(),
        )
    }

    private fun charging(c: EvaluationConfig, m: Metrics): List<CriterionRow> = listOf(dockRow(m), chargeRow(c, m))

    private fun integrated(c: EvaluationConfig, m: Metrics): List<CriterionRow> {
        if (!m.visionOk) {
            return listOf(
                m.visionMissing("1) Başta ${Formats.seconds(c.integratedStaticMs)} dur"),
                m.visionMissing("2) Yaklaşık 1 m git ve dön"),
                m.visionMissing("3) Hedefte ${Formats.seconds(c.integratedStaticMs)} dur"),
                dockRow(m), chargeRow(c, m), m.boxRow("Kutu hiç düşmedi"),
            )
        }
        val firstMove = m.firstNonStaticAt(0)
        val startStill = firstMove ?: m.durationMs
        val moveDone = m.firstTimeWhere { (it.distanceTravelledM ?: 0f) >= c.integratedMoveMinM }
        val turnDone = m.firstTimeWhere { abs(it.headingChangeDeg ?: 0f) >= c.integratedTurnMinDeg }
        val step2At = if (moveDone != null && turnDone != null) maxOf(moveDone, turnDone) else null
        val holdAt = step2At?.let { m.staticRunAfter(it, c.integratedStaticMs, until = m.dockedAt) }
        return listOf(
            CriterionRow(
                "1) Başta dur", Formats.seconds(startStill), "≥ ${Formats.seconds(c.integratedStaticMs)}",
                status(startStill >= c.integratedStaticMs),
            ),
            CriterionRow(
                "2) Yaklaşık 1 m git ve dön",
                "${m.maxDistance?.let(Formats::meters) ?: "—"} · ${m.maxAbsTurn?.let { dec(it, 0) + "°" } ?: "—"}",
                "≥ ${Formats.meters(c.integratedMoveMinM)} · ≥ ${dec(c.integratedTurnMinDeg, 0)}°",
                status(step2At != null),
            ),
            CriterionRow(
                "3) Hedefte dur", holdAt?.let { "${Formats.seconds(it)}'de" } ?: "yok",
                "≥ ${Formats.seconds(c.integratedStaticMs)} hareketsiz", status(holdAt != null),
            ),
            dockRow(m),
            chargeRow(c, m),
            m.boxRow("Kutu hiç düşmedi"),
        )
    }

    // --- Ortak satırlar ------------------------------------------------------------------------

    private fun tiltRow(c: EvaluationConfig, m: Metrics): CriterionRow {
        val tilt = m.maxAbsTilt ?: return CriterionRow("En büyük |eğim|", "robot verisi yok", "≤ ${Formats.tilt(c.tipOverDeg)}°", CriterionStatus.NOT_MEASURED)
        return CriterionRow("En büyük |eğim|", "${Formats.tilt(tilt)}°", "≤ ${Formats.tilt(c.tipOverDeg)}°", status(tilt <= c.tipOverDeg))
    }

    private fun dockRow(m: Metrics): CriterionRow = when {
        m.dockedAt != null -> CriterionRow("İstasyona yerleşme", "${Formats.seconds(m.dockedAt)}'de", "yerleşti", CriterionStatus.MET)
        !m.visionOk -> m.visionMissing("İstasyona yerleşme")
        else -> CriterionRow("İstasyona yerleşme", "yerleşmedi", "yerleşti", CriterionStatus.NOT_MET)
    }

    private fun chargeRow(c: EvaluationConfig, m: Metrics): CriterionRow {
        val name = "Şarj başlangıcı"
        val threshold = "≤ ${Formats.seconds(c.chargeStartMaxDelayMs)} (yerleşmeden sonra)"
        if (m.telemetryEmpty) return CriterionRow(name, "robot verisi yok", threshold, CriterionStatus.NOT_MEASURED)
        val dock = m.dockedAt ?: return CriterionRow(name, "yerleşme yok", threshold, CriterionStatus.NOT_MET)
        val start = m.chargeStartAt ?: return CriterionRow(name, "tespit edilmedi", threshold, CriterionStatus.NOT_MET)
        val delay = start - dock
        return CriterionRow(name, Formats.seconds(delay), threshold, status(delay <= c.chargeStartMaxDelayMs))
    }

    private fun status(ok: Boolean) = if (ok) CriterionStatus.MET else CriterionStatus.NOT_MET

    /** Kayan nokta karşılaştırmasında sınır değerin (0,80 / 1,20 m) geçmesi için. */
    private const val EPS = 1e-4f
}

/** Değerlendirme için türetilen ölçümler. */
private class Metrics(private val d: TaskData, private val c: EvaluationConfig) {
    val durationMs = d.durationMs
    val lostFraction: Float =
        if (d.vision.isEmpty()) 1f else d.vision.count { it.s.visionLost || it.s.positionM == null }.toFloat() / d.vision.size
    val visionOk = d.vision.isNotEmpty() && lostFraction <= c.maxVisionLostFraction
    val last: VisionSample? = d.vision.lastOrNull { it.s.positionM != null }?.s
    val lastPosition = last?.positionM
    val maxDistance: Float? = d.vision.mapNotNull { it.s.distanceTravelledM }.maxOrNull()
    val maxAbsTurn: Float? = d.vision.mapNotNull { it.s.headingChangeDeg?.let(::abs) }.maxOrNull()
    val telemetryEmpty = d.telemetry.isEmpty()
    val maxAbsTilt: Float? = d.telemetry.maxOfOrNull { abs(it.s.tiltDeg) }

    /** Sondaki kesintisiz DURUYOR süresi (görüntü bilinmiyorsa durma sayılmaz). */
    val trailingStaticMs: Long = run {
        val v = d.vision
        if (v.isEmpty() || v.last().s.motion != MotionState.STATIC) return@run 0L
        val lastNonStatic = v.lastOrNull { it.s.motion != MotionState.STATIC }
        v.last().t - (lastNonStatic?.t ?: v.first().t)
    }

    val boxDroppedAt: Long? = d.vision.firstOrNull { it.s.boxOnRobot == false }?.t
    val dockedAt: Long? = d.vision.firstOrNull { it.s.docked == true }?.t
    val chargeStartAt: Long? = dockedAt?.let { chargeStart(it) }

    fun firstNonStaticAt(from: Long): Long? =
        d.vision.firstOrNull { it.t >= from && it.s.motion != null && it.s.motion != MotionState.STATIC }?.t

    fun firstTimeWhere(p: (VisionSample) -> Boolean): Long? = d.vision.firstOrNull { p(it.s) }?.t

    /** [from]'dan sonra (ve [until]'den önce) en az [minMs] süren ilk DURUYOR diliminin başı. */
    fun staticRunAfter(from: Long, minMs: Long, until: Long?): Long? {
        var runStart: Long? = null
        for (v in d.vision) {
            if (v.t < from) continue
            if (until != null && v.t > until) break
            if (v.s.motion == MotionState.STATIC) {
                if (runStart == null) runStart = v.t
                if (v.t - runStart >= minMs) return runStart
            } else runStart = null
        }
        return null
    }

    fun boxRow(name: String = "Kutu robot üzerinde"): CriterionRow {
        val known = d.vision.mapNotNull { it.s.boxOnRobot }
        return when {
            known.isEmpty() -> CriterionRow(name, "kutu görülmedi", "düşmedi", CriterionStatus.NOT_MEASURED)
            boxDroppedAt != null -> CriterionRow(name, "düştü (${Formats.seconds(boxDroppedAt)})", "düşmedi", CriterionStatus.NOT_MET)
            else -> CriterionRow(name, "robot üzerinde", "düşmedi", CriterionStatus.MET)
        }
    }

    fun visionMissing(name: String) = CriterionRow(
        name,
        if (d.vision.isEmpty()) "kamera verisi yok" else "görüş kaybı %${dec(lostFraction * 100, 0)}",
        "görüntü gerekli", CriterionStatus.NOT_MEASURED,
    )

    /**
     * Şarj başlangıcı (bölüm 7-C): yerleşmiş, eğim son 2 s'de 2°'den az değişmiş ve pil yükseliyor
     * (battery_mv varsa son 3 s'de ≥ 50 mV artış, yoksa yüzdede artış).
     */
    private fun chargeStart(dockT: Long): Long? {
        val tel = d.telemetry
        val pctAtDock = tel.lastOrNull { it.t <= dockT }?.s?.batteryPct ?: tel.firstOrNull()?.s?.batteryPct
        for (x in tel) {
            if (x.t < dockT) continue
            val tiltWin = tel.filter { it.t in (x.t - c.chargeTiltWindowMs)..x.t }
            if (tiltWin.size < 2) continue
            val tiltOk = tiltWin.maxOf { it.s.tiltDeg } - tiltWin.minOf { it.s.tiltDeg } < c.chargeTiltMaxChangeDeg
            val mv = x.s.batteryMv
            val rising = if (mv != null) {
                val ref = tel.firstOrNull { it.t >= x.t - c.chargeMvWindowMs && it.s.batteryMv != null }?.s?.batteryMv
                ref != null && mv - ref >= c.chargeMvMinRise
            } else pctAtDock != null && x.s.batteryPct > pctAtDock
            if (tiltOk && rising) return x.t
        }
        return null
    }
}

/** Türkçe ondalık (virgül) biçim. */
internal fun dec(value: Float, scale: Int): String = String.format(Locale.forLanguageTag("tr"), "%.${scale}f", value)
