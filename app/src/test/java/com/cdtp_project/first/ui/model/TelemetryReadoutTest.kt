package com.cdtp_project.first.ui.model

import com.cdtp_project.first.telemetry.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Karşıladığı gereksinimler: G-01 (pil ve eğim canlı gösterilir), G-02 (son veri yaşı ve
 * bağlantı istatistikleri), G-08. Akış yokken hiçbir değer uydurulmaz: hepsi bilinmiyor.
 */
class TelemetryReadoutTest {

    @Test
    fun akisYok_tumDegerlerBilinmiyor() {
        val r = TelemetryReadout.from(sample = null, nowElapsedMs = 10_000, stats = null)
        assertNull(r.tiltDeg)
        assertNull(r.batteryPct)
        assertNull(r.batteryMv)
        assertNull(r.seq)
        assertNull(r.robotTimeMs)
        assertNull(r.lastDataAgeMs)
        assertNull(r.stats)
    }

    @Test
    fun sonOrnek_degerlereVeVeriYasinaCevrilir() {
        val s = TelemetrySample(152, 152_034, 78, -1.25f, 11_870, receivedAtElapsedMs = 9_600)
        val stats = LinkStats(gapCount = 1, longestGapMs = 3_000, lostLines = 2, malformedLines = 1, meanIntervalMs = 1_003)
        val r = TelemetryReadout.from(s, nowElapsedMs = 10_000, stats = stats)
        assertEquals(-1.25f, r.tiltDeg!!, 0f)
        assertEquals(78, r.batteryPct)
        assertEquals(11_870, r.batteryMv)
        assertEquals(152L, r.seq)
        assertEquals(152_034L, r.robotTimeMs)
        assertEquals(400L, r.lastDataAgeMs)
        assertEquals(stats, r.stats)
    }

    @Test
    fun saatGeriGorunurse_yasSifir() {
        val s = TelemetrySample(1, 1_000, 50, 0f, null, receivedAtElapsedMs = 10_000)
        assertEquals(0L, TelemetryReadout.from(s, nowElapsedMs = 9_990, stats = null).lastDataAgeMs)
    }

    @Test
    fun egimSeviyesi_esiklerYapilandirmadan() {
        val c = com.cdtp_project.first.evaluation.EvaluationConfig()
        assertEquals(TiltBand.NORMAL, tiltBand(null, c))
        assertEquals(TiltBand.NORMAL, tiltBand(7.9f, c))
        assertEquals(TiltBand.ABOVE_RECOVERY, tiltBand(-8f, c))
        assertEquals(TiltBand.ABOVE_RECOVERY, tiltBand(30f, c))
        assertEquals(TiltBand.TIPPED, tiltBand(-30.1f, c))
    }
}
