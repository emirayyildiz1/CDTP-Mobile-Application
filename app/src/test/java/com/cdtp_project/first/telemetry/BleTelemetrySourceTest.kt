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

/**
 * Karşıladığı gereksinimler: G-01 (BLE telemetri akışı), G-03/G-04 (satır sonsuz ve bozuk bildirim),
 * G-06 (0,5 s → 1 s → 2 s aralıkla yeniden bağlanma). GATT yerine sahte [BleLink] kullanılır.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BleTelemetrySourceTest {

    private fun TestScope.source(link: BleLink) =
        BleTelemetrySource(link, backgroundScope, clock = { testScheduler.currentTime })

    private fun TestScope.collectLines(source: TelemetrySource): List<ReceivedLine> {
        val out = mutableListOf<ReceivedLine>()
        backgroundScope.launch { source.lines.collect { out += it } }
        runCurrent()
        return out
    }

    @Test
    fun herBildirim_satirSonuOlmadanDa_birSatirdir() = runTest {
        val source = source { onReady, onBytes ->
            onReady()
            listOf("1,1000,85.0,S", "2,2000,85.0,F\r\n", "bozuk", "9".repeat(200))
                .forEach { onBytes(it.toByteArray()) }
            awaitCancellation()
        }
        val lines = collectLines(source)
        source.start()
        runCurrent()

        assertEquals(ConnectionState.Connected, source.connection.value)
        assertEquals(listOf("1,1000,85.0,S", "2,2000,85.0,F", "bozuk", "9".repeat(129)), lines.map { it.text })
        assertEquals(
            listOf(RobotCommand.STOP, RobotCommand.FORWARD),
            lines.take(2).map { (it.result as ParseResult.Ok).sample.command },
        )
        assertTrue(lines.drop(2).all { it.result is ParseResult.Malformed })
    }

    @Test
    fun baglanamazsa_artanAraliklarlaDener() = runTest {
        val attempts = mutableListOf<Long>()
        val source = source { _, _ ->
            attempts += testScheduler.currentTime
            throw IOException()
        }
        source.start()
        advanceTimeBy(6_000)
        assertEquals(listOf(0L, 500L, 1_500L, 3_500L, 5_500L), attempts)
        assertEquals(ConnectionState.Reconnecting(5), source.connection.value)
    }

    @Test
    fun kopunca_yenidenBaglanir_veSayacSifirlanir() = runTest {
        var calls = 0
        val source = source { onReady, _ ->
            if (++calls == 2) throw IOException()
            onReady()
            if (calls == 1) throw IOException()
            awaitCancellation()
        }
        source.start()
        runCurrent()
        assertEquals(ConnectionState.Reconnecting(1), source.connection.value)
        advanceTimeBy(501)
        assertEquals(ConnectionState.Reconnecting(2), source.connection.value)
        advanceTimeBy(1_000)
        assertEquals(ConnectionState.Connected, source.connection.value)
    }

    @Test
    fun durdurulunca_baglantiKapanir_veYenidenDenenmez() = runTest {
        var open = 0
        var calls = 0
        val source = source { onReady, _ ->
            calls++
            open++
            try {
                onReady()
                awaitCancellation()
            } finally {
                open--
            }
        }
        source.start()
        runCurrent()
        assertEquals(1, open)
        source.stop()
        advanceTimeBy(10_000)
        assertEquals(0, open)
        assertEquals(1, calls)
        assertEquals(ConnectionState.Disconnected, source.connection.value)
    }
}
