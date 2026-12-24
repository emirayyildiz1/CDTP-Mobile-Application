package com.cdtp_project.first.telemetry

import com.cdtp_project.first.ui.model.LinkStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Karşıladığı gereksinimler: G-02 (kopma), G-05 (kayıp satır, yeniden başlama). */
class LinkMonitorTest {
    private val monitor = LinkMonitor(gapThresholdMs = 2_000)

    @Test
    fun veriYok_kopmaYok() {
        assertNull(monitor.lastDataAgeMs(5_000))
        assertEquals(LinkStats(), monitor.stats(5_000))
    }

    @Test
    fun kopma_esigiAsinca_surerkenVeBitince_birKezSayilir() {
        monitor.onValid(1, 0)
        assertEquals(0, monitor.stats(2_000).gapCount)
        assertEquals(LinkStats(gapCount = 1, longestGapMs = 2_001), monitor.stats(2_001))
        monitor.onValid(2, 3_000)
        assertEquals(LinkStats(1, 3_000, 0, 0, 3_000), monitor.stats(3_100))
        assertEquals(100L, monitor.lastDataAgeMs(3_100))
    }

    @Test
    fun seqBosluguKayip_geriGitmesiYenidenBaslama() {
        monitor.onValid(10, 0)
        monitor.onValid(13, 1_000)
        assertEquals(2, monitor.stats(1_000).lostLines)
        monitor.onValid(0, 2_000)
        monitor.onValid(1, 3_000)
        assertEquals(2, monitor.stats(3_000).lostLines)
        monitor.onMalformed()
        assertEquals(1, monitor.stats(3_000).malformedLines)
        monitor.reset()
        assertEquals(LinkStats(), monitor.stats(9_000))
    }
}
