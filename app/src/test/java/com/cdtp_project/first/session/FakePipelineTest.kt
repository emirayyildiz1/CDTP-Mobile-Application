package com.cdtp_project.first.session

import com.cdtp_project.first.evaluation.Evaluation
import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.telemetry.ParseResult
import com.cdtp_project.first.telemetry.TelemetryParser
import com.cdtp_project.first.ui.model.CriterionStatus
import com.cdtp_project.first.ui.model.Verdict
import com.cdtp_project.first.vision.FakeScenario
import com.cdtp_project.first.vision.FakeVisionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sahte senaryolarla uçtan uca akış (Bluetooth ve kamera hariç her şey): görüntü örnekleri +
 * robot satırları (gerçek ayrıştırıcıdan) → TestSession → otomatik bitiş → Evaluator.
 * Telefonda SessionManager aynı yolu izler; üstüne kayıt (hash zinciri) ve PDF rapor ekler.
 */
class FakePipelineTest {
    private val cfg = EvaluationConfig()

    private class Run(val e: Evaluation, val s: TestSession, val autoEnded: Boolean)

    private fun run(sc: FakeScenario, task: TaskType, maxMs: Long = 45_000): Run {
        val s = TestSession(cfg)
        s.select(task)
        s.start(0)
        val parser = TelemetryParser()
        var t = 0L
        var auto = false
        while (t <= maxMs) {
            if (t % 1_000 == 0L) {
                FakeTelemetryScript.lineAt(sc, (t / 1_000).toInt())?.let { line ->
                    when (val r = parser.parse(line, t)) {
                        is ParseResult.Ok -> s.onTelemetry(r.sample)
                        is ParseResult.Malformed -> s.onMalformedLine(t)
                    }
                }
            }
            s.onVision(FakeVisionSource.sample(sc, t, t))
            if (s.autoEndDue(t)) { auto = true; break }
            t += 100
        }
        s.finish(t, auto)
        return Run(s.evaluate()!!, s, auto)
    }

    private fun failed(r: Run) = r.e.criteria.filter { it.status != CriterionStatus.MET }.map { it.name }

    /** Her senaryo kendi görevinde beklenen kararı verir ve test kendiliğinden biter. */
    @Test fun everyScenarioOnItsOwnTask() {
        val table = listOf(
            Triple(FakeScenario.STATIC, TaskType.STATIC_BALANCE, Verdict.PASSED),
            Triple(FakeScenario.RECOVERY, TaskType.STATIC_BALANCE, Verdict.PASSED),
            Triple(FakeScenario.TIP_OVER, TaskType.STATIC_BALANCE, Verdict.FAILED),
            Triple(FakeScenario.FORWARD_1M, TaskType.GUIDE_FORWARD, Verdict.PASSED),
            Triple(FakeScenario.BACKWARD_1M, TaskType.GUIDE_BACKWARD, Verdict.PASSED),
            Triple(FakeScenario.TURN_RIGHT_90, TaskType.GUIDE_RIGHT, Verdict.PASSED),
            Triple(FakeScenario.TURN_LEFT_90, TaskType.GUIDE_LEFT, Verdict.PASSED),
            Triple(FakeScenario.BOX_DROP, TaskType.GUIDE_FORWARD, Verdict.FAILED),
            Triple(FakeScenario.LINK_GAP, TaskType.GUIDE_FORWARD, Verdict.PASSED),
            Triple(FakeScenario.DOCK, TaskType.CHARGING, Verdict.PASSED),
            Triple(FakeScenario.DOCK_NO_CHARGE, TaskType.CHARGING, Verdict.FAILED),
            Triple(FakeScenario.INTEGRATED, TaskType.INTEGRATED, Verdict.PASSED),
        )
        assertEquals("her senaryo tabloda", FakeScenario.entries.toSet(), table.map { it.first }.toSet())
        for ((sc, task, verdict) in table) {
            val r = run(sc, task)
            assertEquals("$sc / $task: ${failed(r)}", verdict, r.e.verdict)
            assertTrue("$sc / $task kendiliğinden bitmeli", r.autoEnded)
        }
    }

    @Test fun failuresNameTheRightCriterion() {
        assertEquals(listOf("En büyük |eğim|"), failed(run(FakeScenario.TIP_OVER, TaskType.STATIC_BALANCE)))
        assertEquals(listOf("Kutu robot üzerinde"), failed(run(FakeScenario.BOX_DROP, TaskType.GUIDE_FORWARD)))
        assertEquals(listOf("Şarj başlangıcı"), failed(run(FakeScenario.DOCK_NO_CHARGE, TaskType.CHARGING)))
    }

    /** Yanlış görev seçilirse KALDI (ör. ileri giden robotla Geri görevi). */
    @Test fun wrongTaskFails() {
        listOf(
            FakeScenario.FORWARD_1M to TaskType.GUIDE_BACKWARD,
            FakeScenario.TURN_RIGHT_90 to TaskType.GUIDE_LEFT,
            FakeScenario.FORWARD_1M to TaskType.STATIC_BALANCE,
            FakeScenario.DOCK to TaskType.INTEGRATED,
            FakeScenario.STATIC to TaskType.CHARGING,
        ).forEach { (sc, task) ->
            assertEquals("$sc / $task", Verdict.FAILED, run(sc, task, maxMs = 35_000).e.verdict)
        }
    }

    @Test fun chargeStartsWithinFiveSecondsOfDocking() {
        for (sc in listOf(FakeScenario.DOCK, FakeScenario.INTEGRATED)) {
            val e = run(sc, if (sc == FakeScenario.DOCK) TaskType.CHARGING else TaskType.INTEGRATED).e
            val delay = e.chargeStartAtMs!! - e.dockedAtMs!!
            assertTrue("$sc gecikme $delay ms", delay in 1_000..cfg.chargeStartMaxDelayMs)
        }
    }

    @Test fun recoveryIsCounted() {
        val r = run(FakeScenario.RECOVERY, TaskType.STATIC_BALANCE)
        assertEquals(1, r.s.recovery.recoveries)
        assertEquals(10f, r.e.maxAbsTiltDeg!!, 0.2f)
    }

    /** Bağlantı kopması ve bozuk satır kayıt istatistiğine girer, kararı bozmaz. */
    @Test fun linkGapAndMalformedLineAreCounted() {
        val r = run(FakeScenario.LINK_GAP, TaskType.GUIDE_FORWARD)
        val st = SessionManager.linkStats(
            r.s.lineArrivalTimes, r.s.telemetrySamples.map { it.s.seq }, r.e.durationMs, r.s.malformedLines,
        )
        assertEquals(1, st.gapCount)
        assertEquals(4_000L, st.longestGapMs)
        assertEquals(1, st.malformedLines)
        assertEquals(4, st.lostLines) // 3 sessiz saniye + bozuk satırın seq'i
        // Normal senaryoda kopma yok.
        val n = run(FakeScenario.FORWARD_1M, TaskType.GUIDE_FORWARD)
        val ns = SessionManager.linkStats(n.s.lineArrivalTimes, n.s.telemetrySamples.map { it.s.seq }, n.e.durationMs, n.s.malformedLines)
        assertEquals(0, ns.gapCount); assertEquals(0, ns.lostLines); assertEquals(0, ns.malformedLines)
    }
}
