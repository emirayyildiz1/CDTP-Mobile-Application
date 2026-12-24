package com.cdtp_project.first.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Karşıladığı gereksinimler: G-01, G-04, G-06 (robot kaynağı: akış, bozuk bildirim, yeniden bağlanma). */
@OptIn(ExperimentalCoroutinesApi::class)
class RobotTelemetrySourceTest {

    private fun TestScope.ble(link: BleLink) =
        BleRobotTelemetrySource({ link }, backgroundScope, clock = { testScheduler.currentTime })

    private fun TestScope.collect(source: RobotTelemetrySource): List<RobotTelemetry> {
        val out = mutableListOf<RobotTelemetry>()
        backgroundScope.launch { source.telemetry.collect { out += it } }
        runCurrent()
        return out
    }

    @Test
    fun bozukBildirim_atlanir_sayilir_akisSurer() = runTest {
        val source = ble { onReady, onBytes ->
            onReady()
            listOf("1,1000,78,-1.25", "bozuk", "", "2,2000,78,0.5\n").forEach { onBytes(it.toByteArray()) }
            onBytes(byteArrayOf(-1, -2, 0))
            awaitCancellation()
        }
        val got = collect(source)
        source.connect("AA")
        runCurrent()
        assertEquals(LinkState.Connected, source.link.value)
        assertEquals(listOf(1L, 2L), got.map { it.seq })
        assertEquals(3, source.malformedCount.value)
    }

    @Test
    fun baglanamazsa_artanAraliklarlaDener_kesilinceDurur() = runTest {
        val attempts = mutableListOf<Long>()
        val source = ble { _, _ ->
            attempts += testScheduler.currentTime
            throw IOException()
        }
        source.connect("AA")
        advanceTimeBy(6_000)
        assertEquals(listOf(0L, 500L, 1_500L, 3_500L, 5_500L), attempts)
        assertEquals(LinkState.Reconnecting(5), source.link.value)

        source.disconnect()
        advanceTimeBy(10_000)
        assertEquals(5, attempts.size)
        assertEquals(LinkState.Disconnected, source.link.value)
    }

    @Test
    fun yenidenConnect_oncekiBaglantiyiKapatir() = runTest {
        var open = 0
        val source = ble { onReady, _ ->
            open++
            try {
                onReady()
                awaitCancellation()
            } finally {
                open--
            }
        }
        source.connect("AA")
        runCurrent()
        source.connect("BB")
        runCurrent()
        assertEquals(1, open)
        source.disconnect()
        assertEquals(0, open)
    }

    @Test
    fun sahteKaynak_normal_birHz_gap_3sSessizlik() = runTest {
        val clock = { testScheduler.currentTime }
        val normal = FakeRobotTelemetrySource(backgroundScope, clock, RobotFakeScenario.NORMAL)
        val a = collect(normal)
        normal.connect("")
        advanceTimeBy(20_001)
        assertEquals(21, a.size)
        assertTrue(a.all { it.batteryPct == 78 && it.tiltDeg in -1f..1f })

        val gap = FakeRobotTelemetrySource(backgroundScope, clock, RobotFakeScenario.GAP)
        val b = collect(gap)
        gap.connect("")
        advanceTimeBy(20_001)
        assertEquals(3_000L, b.zipWithNext { x, y -> y.receivedAtElapsedMs - x.receivedAtElapsedMs }.max())
        assertEquals(0, gap.malformedCount.value)
    }
}
