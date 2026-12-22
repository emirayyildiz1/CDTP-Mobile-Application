package com.cdtp_project.first.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Karşıladığı gereksinimler: G-01 (1 Hz telemetri akışı), G-02/G-05 (kopma, seq atlama ve
 * ROBOT_RESTART senaryoları üretilir), G-04 (bozuk satırlar gerçek parser'dan geçer ve
 * akışı bozmaz), G-22 (toparlanma senaryosu), G-11 (şarj senaryosu).
 * Entegrasyon testi: FakeTelemetrySource → TelemetryParser, sanal zamanla (prompt.txt 5.3).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeTelemetrySourceTest {

    private class Collected(val lines: MutableList<ReceivedLine> = mutableListOf()) {
        val samples get() = lines.mapNotNull { (it.result as? ParseResult.Ok)?.sample }
        val malformed get() = lines.filter { it.result is ParseResult.Malformed }
    }

    /** Kaynağı [seconds] saniye sanal zamanda çalıştırır ve gelen satırları toplar. */
    private suspend fun TestScope.run(scenario: FakeScenario, seconds: Int): Pair<FakeTelemetrySource, Collected> {
        val source = FakeTelemetrySource(
            scope = backgroundScope,
            clock = { testScheduler.currentTime },
            scenario = scenario,
        )
        val out = Collected()
        backgroundScope.launch { source.lines.collect { out.lines += it } }
        runCurrent()
        source.start()
        advanceTimeBy(seconds * 1_000L - 1) // [0, seconds) aralığı: tam `seconds` satır zamanı
        runCurrent()
        return source to out
    }

    @Test
    fun normal_birHz_ardisikSeq_kucukEgim() = runTest {
        val (source, out) = run(FakeScenario.NORMAL, 10)
        val s = out.samples
        assertEquals(10, s.size)
        assertTrue(out.malformed.isEmpty())
        s.zipWithNext().forEach { (a, b) ->
            assertEquals(1L, b.seq - a.seq)
            assertEquals(1_000L, b.receivedAtElapsedMs - a.receivedAtElapsedMs)
        }
        assertTrue(s.all { abs(it.tiltDeg!!) <= 1f })
        assertTrue(s.all { it.batteryMv != null })
        assertEquals(ConnectionState.Connected, source.connection.value)
    }

    @Test
    fun durdurulunca_baglantiKesik_veVeriGelmez() = runTest {
        val (source, out) = run(FakeScenario.NORMAL, 3)
        source.stop()
        val count = out.lines.size
        advanceTimeBy(5_000); runCurrent()
        assertEquals(count, out.lines.size)
        assertEquals(ConnectionState.Disconnected, source.connection.value)
    }

    @Test
    fun gap3s_ucSaniyelikBosluk_veKayipSatir() = runTest {
        val (_, out) = run(FakeScenario.GAP_3S, 40)
        val pairs = out.samples.zipWithNext()
        assertTrue(pairs.any { (a, b) -> b.receivedAtElapsedMs - a.receivedAtElapsedMs == 3_000L })
        assertTrue(pairs.all { (a, b) -> b.receivedAtElapsedMs - a.receivedAtElapsedMs in setOf(1_000L, 3_000L) })
        assertTrue("Boşlukta gönderilen satırlar kaybolur", pairs.any { (a, b) -> b.seq - a.seq > 1 })
    }

    @Test
    fun skipSeq_seqAtlar_zamanlamaDuzenli() = runTest {
        val (_, out) = run(FakeScenario.SKIP_SEQ, 30)
        val pairs = out.samples.zipWithNext()
        assertTrue(pairs.any { (a, b) -> b.seq - a.seq > 1 })
        assertTrue(pairs.all { (a, b) -> b.receivedAtElapsedMs - a.receivedAtElapsedMs == 1_000L })
    }

    @Test
    fun malformed_bozukSatirlarParserdanGecer_akisSurer() = runTest {
        val (_, out) = run(FakeScenario.MALFORMED, 30)
        assertTrue(out.malformed.size >= 3)
        assertEquals(30, out.lines.size)
        assertTrue(out.samples.size >= 20)
    }

    @Test
    fun recovery_sekizDereceUstu_onSaniyeIcindeIkiDerecenin_altinaDoner() = runTest {
        val (_, out) = run(FakeScenario.RECOVERY, 30)
        val s = out.samples
        val trigger = s.first { abs(it.tiltDeg!!) >= 8f }
        val after = s.filter { it.receivedAtElapsedMs >= trigger.receivedAtElapsedMs }
        val settled = after.first { abs(it.tiltDeg!!) <= 2f && it.receivedAtElapsedMs > trigger.receivedAtElapsedMs + 2_000 }
        assertTrue(settled.receivedAtElapsedMs - trigger.receivedAtElapsedMs <= 10_000)
        val hold = after.filter { it.receivedAtElapsedMs in settled.receivedAtElapsedMs..settled.receivedAtElapsedMs + 1_000 }
        assertTrue(hold.size >= 2 && hold.all { abs(it.tiltDeg!!) <= 2f })
    }

    @Test
    fun charging_gerilimUcSaniyede_enAz50mVArtar() = runTest {
        val (_, out) = run(FakeScenario.CHARGING, 40)
        val s = out.samples
        val rising = s.windowed(4).any { w -> w.last().batteryMv!! - w.first().batteryMv!! >= 50 }
        assertTrue(rising)
        assertTrue("Yüzde de artar", s.last().batteryPct!! > s.first().batteryPct!!)
        assertTrue("Başta şarj yok", s.take(5).zipWithNext().all { (a, b) -> b.batteryMv!! <= a.batteryMv!! })
    }

    @Test
    fun robotRestart_seqVeZamanSifirlanir() = runTest {
        val (_, out) = run(FakeScenario.ROBOT_RESTART, 30)
        val back = out.samples.zipWithNext().filter { (a, b) -> b.seq < a.seq }
        assertEquals(1, back.size)
        assertEquals(0L, back.single().second.seq)
        assertTrue(back.single().second.robotTimeMs < back.single().first.robotTimeMs)
    }

    @Test
    fun tumSenaryolar_bozukDisindakiSatirlarGecerli() = runTest {
        FakeScenario.entries.filter { it != FakeScenario.MALFORMED }.forEach { sc ->
            val gen = FakeLineGenerator(sc, seed = 1)
            repeat(200) { tick ->
                val line = gen.lineAt(tick) ?: return@repeat
                val r = TelemetryParser().parse(line, 0)
                assertTrue("$sc tick $tick: '$line' → $r", r is ParseResult.Ok)
            }
        }
    }

    @Test
    fun ayniTohum_ayniSatirlar() {
        FakeScenario.entries.forEach { sc ->
            val a = FakeLineGenerator(sc, seed = 7)
            val b = FakeLineGenerator(sc, seed = 7)
            repeat(100) { assertEquals(a.lineAt(it), b.lineAt(it)) }
        }
    }
}
