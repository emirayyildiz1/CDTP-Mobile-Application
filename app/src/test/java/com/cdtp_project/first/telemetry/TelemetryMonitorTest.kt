package com.cdtp_project.first.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Karşılanan gereksinimler (entegrasyon seviyesi: sahte kaynak + izleyici + sanal saat):
 * G-01 (son örnek canlı yayınlanır), G-02 (kopma tespiti), G-05 (kayıp satır sayımı).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TelemetryMonitorTest {

    private fun TestScope.monitorFor(source: TelemetrySource) =
        TelemetryMonitor(source, clock = { testScheduler.currentTime })

    @Test
    fun normalAkis_kopmaYok_sonOrnekGuncel() = runTest {
        val monitor = monitorFor(FakeTelemetrySource(maxLines = 10))
        assertNull(monitor.latestSample.value)

        monitor.run()

        val s = monitor.stats.value
        assertEquals(10, s.samplesReceived)
        assertEquals(0, s.dropoutCount)
        assertEquals(0, s.lostLines)
        assertEquals(10L, monitor.latestSample.value?.seq)
    }

    @Test
    fun ucSaniyelikDuraklama_suresinceKopmaGorunur() = runTest {
        // seq 2 (t=1000) sonrası 3 s ek bekleme → seq 3 t=5000'de gelir (4 s boşluk).
        val monitor = monitorFor(FakeTelemetrySource(pauseAfterSeq = mapOf(2L to 3000L), maxLines = 5))
        val job = launch { monitor.run() }

        advanceTimeBy(2900) // boşluk 1900 ms
        runCurrent()
        assertFalse(monitor.stats.value.isDroppedOut)

        advanceTimeBy(300) // boşluk ~2200 ms: watchdog yeni satır beklemeden yakalar
        runCurrent()
        assertTrue(monitor.stats.value.isDroppedOut)
        assertEquals(1, monitor.stats.value.dropoutCount)

        advanceUntilIdle()
        job.join()
        val s = monitor.stats.value
        assertFalse(s.isDroppedOut)
        assertEquals(1, s.dropoutCount)
        assertEquals(4000, s.longestGapMs)
    }

    @Test
    fun atlananSeq_kayipSayilir_tekSatirKaybiKopmaDegil() = runTest {
        val monitor = monitorFor(FakeTelemetrySource(skippedSeqs = setOf(3L), maxLines = 5))
        monitor.run()
        val s = monitor.stats.value
        assertEquals(1, s.lostLines)
        assertEquals(0, s.dropoutCount) // boşluk tam 2000 ms
        assertEquals(2000, s.longestGapMs)
    }

    @Test
    fun ikiArdisikKayip_kopmaVeKayipBirlikte() = runTest {
        val monitor = monitorFor(FakeTelemetrySource(skippedSeqs = setOf(3L, 4L), maxLines = 5))
        monitor.run()
        val s = monitor.stats.value
        assertEquals(2, s.lostLines)
        assertEquals(1, s.dropoutCount)
        assertEquals(3000, s.longestGapMs)
    }

    @Test
    fun runBitince_watchdogDurur() = runTest {
        val monitor = monitorFor(FakeTelemetrySource(maxLines = 2))
        monitor.run() // dönmezse test zaman aşımına uğrar
        assertEquals(2, monitor.stats.value.samplesReceived)
    }
}
