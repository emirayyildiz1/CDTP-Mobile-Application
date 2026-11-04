package com.cdtp_project.first.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Karşılanan gereksinimler (entegrasyon seviyesi: kaynak + ayrıştırıcı birlikte):
 * G-01 (1 Hz örnek), G-04 (bozuk satır atlanır, hata sayacı artar),
 * G-05 (test için atlanan seq üretimi), G-02 (test için duraklama üretimi).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeTelemetrySourceTest {

    /** Her örneğin sanal zamandaki geliş anıyla birlikte toplanması. */
    private suspend fun TestScope.collectTimed(
        source: TelemetrySource,
        count: Int,
    ): List<Pair<Long, TelemetrySample>> =
        source.samples.take(count).map { currentTime to it }.toList()

    @Test
    fun saniyedeBirOrnek_seqBirerArtar() = runTest {
        val got = collectTimed(FakeTelemetrySource(), 4)
        assertEquals(listOf(0L, 1000L, 2000L, 3000L), got.map { it.first })
        assertEquals(listOf(1L, 2L, 3L, 4L), got.map { it.second.seq })
        assertEquals(listOf(0L, 1000L, 2000L, 3000L), got.map { it.second.robotTimeMs })
    }

    @Test
    fun degerlerGecerliAraliktaKalir() = runTest {
        val got = FakeTelemetrySource().samples.take(200).toList()
        assertTrue(got.all { it.batteryPct in 0..100 })
        assertTrue(got.all { it.tiltDeg in -90.0..90.0 })
    }

    @Test
    fun turkceYerelAyardaDaNoktaliOndalikUretir() = runTest {
        val old = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr-TR"))
        try {
            val source = FakeTelemetrySource()
            val got = source.samples.take(5).toList()
            assertEquals(5, got.size)
            assertEquals(0L, source.parseErrorCount.value)
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun atlananSeqGonderilmez() = runTest {
        val got = collectTimed(FakeTelemetrySource(skippedSeqs = setOf(3L)), 3)
        assertEquals(listOf(1L, 2L, 4L), got.map { it.second.seq })
        // Satır kaybolsa da robotun zamanı ilerler.
        assertEquals(listOf(0L, 1000L, 3000L), got.map { it.first })
        assertEquals(3000L, got[2].second.robotTimeMs)
    }

    @Test
    fun duraklamaSatirlarArasindaBoslukOlusturur() = runTest {
        val got = collectTimed(FakeTelemetrySource(pauseAfterSeq = mapOf(2L to 3000L)), 3)
        assertEquals(listOf(0L, 1000L, 5000L), got.map { it.first })
        assertEquals(listOf(1L, 2L, 3L), got.map { it.second.seq })
    }

    @Test
    fun bozukSatirAtlanirVeHataSayaciArtar() = runTest {
        val source = FakeTelemetrySource(corruptSeqs = setOf(2L, 4L))
        val got = source.samples.take(3).toList()
        assertEquals(listOf(1L, 3L, 5L), got.map { it.seq })
        assertEquals(2L, source.parseErrorCount.value)
    }

    @Test
    fun maxLinesSonrasiAkisBiter() = runTest {
        val got = FakeTelemetrySource(maxLines = 3).samples.toList()
        assertEquals(3, got.size)
    }

    @Test
    fun baglantiDurumu_toplamaSuresinceBagli() = runTest {
        val source = FakeTelemetrySource()
        assertEquals(ConnectionState.Disconnected, source.connectionState.value)

        val job = launch { source.samples.collect() }
        runCurrent()
        assertEquals(ConnectionState.Connected, source.connectionState.value)

        advanceTimeBy(2500)
        assertEquals(ConnectionState.Connected, source.connectionState.value)

        job.cancel()
        runCurrent()
        assertEquals(ConnectionState.Disconnected, source.connectionState.value)
    }

    @Test
    fun maxLinesBitinceBaglantiKesikOlur() = runTest {
        val source = FakeTelemetrySource(maxLines = 2)
        source.samples.toList()
        assertEquals(ConnectionState.Disconnected, source.connectionState.value)
    }
}
