package com.cdtp_project.first.ui.model

import com.cdtp_project.first.telemetry.BleTelemetrySource
import com.cdtp_project.first.telemetry.FakeScenario
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.LastRobotStore
import com.cdtp_project.first.telemetry.RobotCommand
import com.cdtp_project.first.telemetry.RobotScanner
import com.cdtp_project.first.telemetry.ScannedRobot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** Karşıladığı gereksinimler: G-01 (canlı gösterim), G-02 (veri yaşı), G-20 (arama, son cihaz). */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionControllerTest {

    private class MemoryStore(var robot: ScannedRobot? = null) : LastRobotStore {
        override fun load() = robot
        override fun save(robot: ScannedRobot) {
            this.robot = robot
        }
    }

    private val robot = ScannedRobot("ROBOT-01", "AA", hasTelemetryService = true)
    private val store = MemoryStore()

    private fun TestScope.controller(
        robotLines: List<String> = listOf("1,1000,78.0,F"),
        scanner: RobotScanner = RobotScanner { flow { emit(robot); emit(robot); awaitCancellation() } },
    ): ConnectionController {
        val clock = { testScheduler.currentTime }
        return ConnectionController(
            scope = backgroundScope,
            clock = clock,
            scanner = scanner,
            lastRobot = store,
            robotSource = {
                // Satırlarını gönderip susan robot.
                BleTelemetrySource({ onReady, onBytes ->
                    onReady()
                    robotLines.forEach { onBytes(it.toByteArray()) }
                    awaitCancellation()
                }, backgroundScope, clock)
            },
            fakeSource = { FakeTelemetrySource(backgroundScope, clock, FakeScenario.NORMAL) },
            scanDurationMs = 10_000,
        ).also { c ->
            backgroundScope.launch { c.state.collect {} }
            runCurrent()
        }
    }

    @Test
    fun arama_baglanma_veriYasi_kesme() = runTest {
        val c = controller()
        c.startScan()
        runCurrent()
        assertEquals(ScanState.SCANNING, c.state.value.scan)
        assertEquals(listOf(RobotDevice("ROBOT-01", "AA", lastUsed = false, isRobot = true)), c.state.value.devices)

        c.connect()
        runCurrent()
        assertEquals(ScanState.FINISHED, c.state.value.scan)
        assertEquals(78, c.state.value.telemetry.batteryPct)
        assertEquals(RobotCommand.FORWARD, c.state.value.telemetry.command)
        assertNull(c.state.value.telemetry.tiltDeg)
        assertEquals(ScannedRobot("ROBOT-01", "AA"), store.robot)

        advanceTimeBy(2_401)
        assertEquals(LinkStatus.Connected("ROBOT-01", 2_400), c.state.value.link)

        c.disconnect()
        runCurrent()
        assertEquals(LinkStatus.Disconnected, c.state.value.link)
        assertNull(c.state.value.telemetry.batteryPct)
    }

    @Test
    fun pilsizSatir_gosterilir_bozukSatirBildirilir() = runTest {
        store.robot = robot
        val c = controller(robotLines = listOf("bozuk", "12,12034,S"))
        c.connect()
        runCurrent()
        assertEquals(12L, c.state.value.telemetry.seq)
        assertEquals(RobotCommand.STOP, c.state.value.telemetry.command)
        assertNull(c.state.value.telemetry.batteryPct)
        assertNull("Geçerli satır uyarıyı kaldırır", c.state.value.malformedLine)

        val bad = controller(robotLines = listOf("12,12034,S", "bozuk"))
        bad.connect()
        runCurrent()
        assertEquals("bozuk", bad.state.value.malformedLine)
        assertEquals(12L, bad.state.value.telemetry.seq)
        bad.disconnect()
        runCurrent()
        assertNull(bad.state.value.malformedLine)
    }

    @Test
    fun arama_suresiDolunca_biter_hataBildirilir() = runTest {
        val c = controller()
        c.startScan()
        advanceTimeBy(10_001)
        assertEquals(ScanState.FINISHED, c.state.value.scan)
        assertNull(c.state.value.problem)

        val failing = controller(scanner = { flow { throw IOException() } })
        failing.startScan()
        runCurrent()
        assertEquals(ConnectionProblem.SCAN_FAILED, failing.state.value.problem)
    }

    @Test
    fun servisYayinlamayanCihaz_listelenir_amaKendiligindenSecilmez() = runTest {
        val c = controller(scanner = { flow { emit(ScannedRobot("ESP32", "BB")); awaitCancellation() } })
        c.startScan()
        runCurrent()
        assertEquals(listOf(RobotDevice("ESP32", "BB", lastUsed = false)), c.state.value.devices)
        assertNull(c.state.value.selectedAddress)

        c.selectDevice("BB")
        c.connect()
        runCurrent()
        assertEquals(LinkStatus.Connected("ESP32", 0), c.state.value.link)
    }

    @Test
    fun sonRobot_aramadanOnerilir() = runTest {
        store.robot = robot
        val s = controller().state.value
        assertEquals("AA", s.selectedAddress)
        assertEquals(listOf(RobotDevice("ROBOT-01", "AA", lastUsed = true)), s.devices)
    }

    @Test
    fun kaynakDegisince_eskiBaglantiKapanir() = runTest {
        val c = controller()
        c.selectSource(SourceKind.FAKE)
        c.connect()
        advanceTimeBy(1_500)
        assertEquals(1L, c.state.value.telemetry.seq)
        c.selectSource(SourceKind.ROBOT_BLUETOOTH)
        runCurrent()
        assertEquals(LinkStatus.Disconnected, c.state.value.link)
    }
}
