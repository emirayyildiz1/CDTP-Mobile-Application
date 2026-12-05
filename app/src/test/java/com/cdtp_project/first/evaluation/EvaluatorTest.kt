package com.cdtp_project.first.evaluation

import com.cdtp_project.first.record.HashChain
import com.cdtp_project.first.record.ChainedEvent
import com.cdtp_project.first.session.RecoveryDetector
import com.cdtp_project.first.session.SessionManager
import com.cdtp_project.first.session.SessionPhase
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.session.TestSession
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.ui.model.CriterionStatus
import com.cdtp_project.first.ui.model.Verdict
import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState
import com.cdtp_project.first.vision.PointM
import com.cdtp_project.first.vision.VisionSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Karşıladığı gereksinimler: G-07, G-09–G-14, G-17, G-22 (prompt.txt bölüm 7, 8, 11). */
class EvaluatorTest {
    private val c = EvaluationConfig()

    private fun v(
        t: Long, motion: MotionState? = MotionState.STATIC, dir: Direction? = null, dist: Float? = 0f,
        progress: Float? = dist, turn: Float? = 0f, box: Boolean? = true, docked: Boolean? = false, lost: Boolean = false,
    ) = TimedVision(
        t,
        VisionSample(
            atElapsedMs = t, motion = motion, direction = dir, positionM = if (lost) null else PointM(0f, 0f),
            headingDeg = 0f, distanceTravelledM = dist, docked = docked, boxOnRobot = box, markerVisible = !lost,
            visionLost = lost, headingChangeDeg = turn, progressM = progress,
        ),
    )

    private fun tel(t: Long, tilt: Float = 0f, pct: Int = 80, mv: Int? = null, seq: Long = t / 1000) =
        TimedTelemetry(t, TelemetrySample(seq, t, pct, tilt, mv, t))

    /** İleri git: 0–2 s dur, 2–6 s hareket, sonra [stopMs] dur; son mesafe [dist]. */
    private fun moveData(dist: Float, stopMs: Long = 3_000, forward: Boolean = true, box: Boolean = true): TaskData {
        val end = 6_000 + stopMs
        val vs = (0..end step 100).map { t ->
            when {
                t < 2_000 -> v(t)
                t < 6_000 -> {
                    val d = dist * (t - 2_000) / 4_000f
                    v(t.toLong(), MotionState.MOVING, if (forward) Direction.FORWARD else Direction.BACKWARD, d, if (forward) d else -d, box = box)
                }
                else -> v(t.toLong(), dist = dist, progress = if (forward) dist else -dist, box = box)
            }
        }
        return TaskData(if (forward) TaskType.GUIDE_FORWARD else TaskType.GUIDE_BACKWARD, end.toLong(), vs, emptyList())
    }

    private fun criterion(e: Evaluation, name: String) = e.criteria.first { it.name == name }.status

    @Test
    fun mesafe_sinirlar_079_080_120_121() {
        assertEquals(CriterionStatus.NOT_MET, criterion(Evaluator.evaluate(moveData(0.79f), c), "Kat edilen mesafe"))
        assertEquals(CriterionStatus.MET, criterion(Evaluator.evaluate(moveData(0.80f), c), "Kat edilen mesafe"))
        assertEquals(CriterionStatus.MET, criterion(Evaluator.evaluate(moveData(1.20f), c), "Kat edilen mesafe"))
        assertEquals(CriterionStatus.NOT_MET, criterion(Evaluator.evaluate(moveData(1.21f), c), "Kat edilen mesafe"))
        assertEquals(Verdict.PASSED, Evaluator.evaluate(moveData(1.0f), c).verdict)
    }

    @Test
    fun ileri_gorevinde_geri_gitmek_kalir() {
        val d = moveData(1.0f, forward = false).copy(task = TaskType.GUIDE_FORWARD)
        val e = Evaluator.evaluate(d, c)
        assertEquals(CriterionStatus.NOT_MET, criterion(e, "Yön"))
        assertEquals(Verdict.FAILED, e.verdict)
        assertEquals(Verdict.PASSED, Evaluator.evaluate(moveData(1.0f, forward = false), c).verdict)
    }

    @Test
    fun durma_3s_gerekli_ve_otomatikBitis() {
        assertEquals(CriterionStatus.NOT_MET, criterion(Evaluator.evaluate(moveData(1.0f, stopMs = 2_800), c), "Ardından durma"))
        assertFalse(Evaluator.autoEndDue(moveData(1.0f, stopMs = 2_800), c))
        assertTrue(Evaluator.autoEndDue(moveData(1.0f, stopMs = 3_000), c))
    }

    @Test
    fun kutuDusunce_kalir() {
        val e = Evaluator.evaluate(moveData(1.0f, box = false), c)
        assertEquals(CriterionStatus.NOT_MET, criterion(e, "Kutu robot üzerinde"))
        assertEquals(Verdict.FAILED, e.verdict)
    }

    @Test
    fun statikDenge_299_300_ve_egimYoksa_olculemedi() {
        fun data(ms: Long, tel: List<TimedTelemetry>) =
            TaskData(TaskType.STATIC_BALANCE, ms, (0..ms step 100).map { v(it) }, tel)
        val tel = (0..30_000L step 1_000).map { tel(it, tilt = 1.5f) }
        assertEquals(CriterionStatus.NOT_MET, criterion(Evaluator.evaluate(data(29_900, tel), c), "Süre"))
        assertEquals(Verdict.PASSED, Evaluator.evaluate(data(30_000, tel), c).verdict)
        // Telemetri yoksa eğim ölçülemez; eksik veriyle asla GEÇTİ verilmez.
        val e = Evaluator.evaluate(data(30_000, emptyList()), c)
        assertEquals(CriterionStatus.NOT_MEASURED, criterion(e, "En büyük |eğim|"))
        assertEquals(Verdict.FAILED, e.verdict)
        // Devrilme
        val tipped = tel.map { if (it.t == 10_000L) tel(it.t, tilt = 31f) else it }
        assertEquals(Verdict.FAILED, Evaluator.evaluate(data(30_000, tipped), c).verdict)
    }

    @Test
    fun gorusKaybi_olculemedi_kalir() {
        val vs = (0..10_000L step 100).map { v(it, lost = it in 2_000..5_000) }
        val e = Evaluator.evaluate(TaskData(TaskType.GUIDE_FORWARD, 10_000, vs, emptyList()), c)
        assertTrue(e.criteria.any { it.status == CriterionStatus.NOT_MEASURED })
        assertEquals(Verdict.FAILED, e.verdict)
    }

    @Test
    fun donus_yonu_ve_aci() {
        fun turn(deg: Float, task: TaskType) = TaskData(task, 6_000, (0..6_000L step 100).map { t ->
            val k = ((t - 1_000).coerceIn(0, 2_000)) / 2_000f
            v(t, if (t in 1_000..3_000) MotionState.TURNING else MotionState.STATIC, turn = deg * k)
        }, emptyList())
        assertEquals(Verdict.PASSED, Evaluator.evaluate(turn(-90f, TaskType.GUIDE_RIGHT), c).verdict)
        assertEquals(Verdict.FAILED, Evaluator.evaluate(turn(90f, TaskType.GUIDE_RIGHT), c).verdict) // yanlış yön
        assertEquals(Verdict.PASSED, Evaluator.evaluate(turn(60f, TaskType.GUIDE_LEFT), c).verdict)
        assertEquals(Verdict.FAILED, Evaluator.evaluate(turn(59f, TaskType.GUIDE_LEFT), c).verdict)
        assertTrue(Evaluator.autoEndDue(turn(-90f, TaskType.GUIDE_RIGHT), c))
    }

    /** Yerleşme 2 s'de; pil gerilimi [riseAtMs]'de 60 mV artar. */
    private fun chargeData(riseAtMs: Long): TaskData {
        val vs = (0..12_000L step 100).map { v(it, docked = it >= 2_000) }
        val tel = (0..12_000L step 1_000).map { tel(it, mv = if (it >= riseAtMs) 12_060 else 12_000) }
        return TaskData(TaskType.CHARGING, 12_000, vs, tel)
    }

    @Test
    fun sarj_50_51_saniye() {
        assertEquals(Verdict.PASSED, Evaluator.evaluate(chargeData(7_000), c).verdict) // 5,0 s
        val late = Evaluator.evaluate(chargeData(8_000), c) // 6,0 s
        assertEquals(CriterionStatus.NOT_MET, criterion(late, "Şarj başlangıcı"))
        // 5,1 s: yerleşme 2,0 s, artış 7,1 s'de görülen satır
        val vs = (0..12_000L step 100).map { v(it, docked = it >= 2_000) }
        val tel = listOf(0L, 1_000, 2_000, 3_000, 4_000, 5_000, 6_000, 7_100, 8_100).map { tel(it, mv = if (it >= 7_100) 12_060 else 12_000) }
        assertEquals(Verdict.FAILED, Evaluator.evaluate(TaskData(TaskType.CHARGING, 12_000, vs, tel), c).verdict)
    }

    @Test
    fun oturum_gecersizGecislerReddedilir() {
        val s = TestSession(c)
        assertFalse(s.start(0)) // görev seçilmeden başlamaz
        assertTrue(s.select(TaskType.GUIDE_FORWARD))
        assertTrue(s.start(1_000))
        assertFalse(s.select(TaskType.STATIC_BALANCE)) // test sürerken görev değişmez
        assertFalse(s.start(1_500))
        assertNull(s.evaluate()) // bitmeden karar yok
        assertTrue(s.finish(5_000, automatic = false))
        assertFalse(s.onVision(v(6_000).s)) // bitmiş teste veri eklenmez
        assertFalse(s.finish(6_000, automatic = false))
        assertEquals(4_000, s.elapsedMs(99_999))
        assertTrue(s.evaluate() != null)
        assertEquals(SessionPhase.EVALUATED, s.phase)
        assertNull(s.evaluate()) // karar bir kez verilir
    }

    @Test
    fun hashZinciri_tekAlanDegisinceBozulurBulunur() {
        val id = "test"
        var prev = HashChain.genesis(id)
        val events = (0 until 5).map { i ->
            val p = HashChain.payload(i.toLong(), i * 100L, "VISION", mapOf("x" to i * 0.5, "ok" to true))
            val h = HashChain.link(prev, p)
            ChainedEvent(i.toLong(), "VISION", p, prev, h).also { prev = h }
        }
        assertNull(HashChain.verify(id, events))
        val tampered = events.toMutableList()
        tampered[2] = tampered[2].copy(payload = tampered[2].payload.replace("1.0", "9.0"))
        assertEquals(2, HashChain.verify(id, tampered))
        assertEquals(1, HashChain.verify(id, events.filterIndexed { i, _ -> i != 1 })) // olay silinmiş
    }

    @Test
    fun baglantiIstatistigi() {
        val s = SessionManager.linkStats(listOf(500, 1_500, 2_500, 6_000, 7_000), listOf(1, 2, 3, 6, 7), 8_000)
        assertEquals(1, s.gapCount) // 2,5 → 6,0 s
        assertEquals(3_500, s.longestGapMs)
        assertEquals(2, s.lostLines)
        val none = SessionManager.linkStats(emptyList(), emptyList(), 10_000)
        assertEquals(1, none.gapCount) // hiç veri yok: bütün test bir kopma
    }

    @Test
    fun toparlanma() {
        val r = RecoveryDetector(c)
        r.onTilt(0, 9f); assertTrue(r.recovering)
        r.onTilt(1_000, 1f); r.onTilt(1_500, 1f); assertTrue(r.recovering)
        r.onTilt(2_000, 1f); assertFalse(r.recovering); assertEquals(1, r.recoveries)
    }
}
