package com.cdtp_project.first.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Karşılanan gereksinimler (birim seviyesi):
 * G-02 (2 s'yi aşan boşluk kopma sayılır; kopma sayısı ve en uzun kopma tutulur),
 * G-05 (seq boşlukları kayıp satır sayılır).
 */
class ConnectionMonitorTest {

    private val monitor = ConnectionMonitor(gapThresholdMs = 2000)

    /** Verilen (seq, geliş anı ms) çiftlerini sırayla besler. */
    private fun feed(vararg samples: Pair<Long, Long>) {
        samples.forEach { (seq, at) -> monitor.onSample(seq, at) }
    }

    @Test
    fun ornekYokken_kopmaSayilmaz() {
        monitor.check(nowMs = 10_000)
        val s = monitor.stats
        assertEquals(0, s.samplesReceived)
        assertEquals(0, s.dropoutCount)
        assertFalse(s.isDroppedOut)
    }

    @Test
    fun normal1Hz_kopmaVeKayipYok() {
        feed(1L to 0L, 2L to 1000L, 3L to 2000L, 4L to 3000L)
        monitor.check(nowMs = 3500)
        val s = monitor.stats
        assertEquals(4, s.samplesReceived)
        assertEquals(0, s.dropoutCount)
        assertEquals(0, s.lostLines)
        assertEquals(1000, s.longestGapMs)
        assertFalse(s.isDroppedOut)
    }

    @Test
    fun tam2000ms_kopmaDegil_2001ms_kopma() {
        feed(1L to 0L, 2L to 2000L)
        assertEquals(0, monitor.stats.dropoutCount)
        feed(3L to 4001L)
        assertEquals(1, monitor.stats.dropoutCount)
        assertEquals(2001, monitor.stats.longestGapMs)
    }

    @Test
    fun kopmaSurerkenTespitEdilir_yeniSatirlaBiter() {
        feed(1L to 0L, 2L to 1000L)

        monitor.check(nowMs = 2900) // 1900 ms boşluk: henüz kopma değil
        assertFalse(monitor.stats.isDroppedOut)

        monitor.check(nowMs = 3500) // 2500 ms boşluk: kopma
        assertTrue(monitor.stats.isDroppedOut)
        assertEquals(1, monitor.stats.dropoutCount)
        assertEquals(2500, monitor.stats.longestGapMs) // canlı güncellenir

        monitor.check(nowMs = 3800) // aynı kopma ikinci kez sayılmaz
        assertEquals(1, monitor.stats.dropoutCount)

        feed(3L to 4000L) // bağlantı geri geldi
        val s = monitor.stats
        assertFalse(s.isDroppedOut)
        assertEquals(1, s.dropoutCount)
        assertEquals(3000, s.longestGapMs)
    }

    @Test
    fun birdenFazlaKopma_ayriSayilir_enUzunuTutulur() {
        feed(1L to 0L, 2L to 3000L, 3L to 4000L, 4L to 9000L, 5L to 10_000L)
        val s = monitor.stats
        assertEquals(2, s.dropoutCount)
        assertEquals(5000, s.longestGapMs)
    }

    @Test
    fun seqAtlamasi_kayipSatirSayilir() {
        feed(1L to 0L, 2L to 1000L, 5L to 4000L, 6L to 5000L, 8L to 7000L)
        assertEquals(3, monitor.stats.lostLines)
    }

    @Test
    fun seqGeriGiderse_robotYenidenBasladi_kayipSayilmaz() {
        feed(10L to 0L, 11L to 1000L, 1L to 2000L, 2L to 3000L)
        assertEquals(0, monitor.stats.lostLines)
        assertEquals(4, monitor.stats.samplesReceived)
    }

    @Test
    fun ayniSeqTekrarlanirsa_kayipSayilmaz() {
        feed(1L to 0L, 1L to 1000L, 2L to 2000L)
        assertEquals(0, monitor.stats.lostLines)
    }

    @Test
    fun reset_istatistikleriSifirlar() {
        feed(1L to 0L, 4L to 5000L)
        monitor.reset()
        assertEquals(ConnectionStats(), monitor.stats)
    }
}
