package com.cdtp_project.first.ui.model

import com.cdtp_project.first.telemetry.BleLink
import com.cdtp_project.first.telemetry.BleRobotTelemetrySource
import com.cdtp_project.first.telemetry.BleTelemetrySource
import com.cdtp_project.first.telemetry.FakeRobotTelemetrySource
import com.cdtp_project.first.telemetry.FakeScenario
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.LastRobotStore
import com.cdtp_project.first.telemetry.LinkMonitor
import com.cdtp_project.first.telemetry.MonitoredTelemetrySource
import com.cdtp_project.first.telemetry.RobotCommand
import com.cdtp_project.first.telemetry.RobotFakeScenario
import com.cdtp_project.first.telemetry.RobotScanner
import com.cdtp_project.first.telemetry.ScannedRobot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** İki bağlantı birlikte: bağımsızlık, ayrı izleme, ortak durum. G-01, G-02, G-06, G-20. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveTelemetryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class MemoryStore(var device: ScannedRobot? = null) : LastRobotStore {
        override fun load() = device
        override fun save(robot: ScannedRobot) {
            device = robot
        }
    }

    /** Saniyede bir satır gönderen, [drop] tamamlanınca kopan cihaz. */
    private class Device(private val line: (Int) -> String) : BleLink {
        var drop = CompletableDeferred<Unit>()
        var reachable = true
        private var seq = 0

        override suspend fun stream(onReady: () -> Unit, onBytes: (ByteArray) -> Unit) {
            if (!reachable) throw IOException()
            onReady()
            while (!drop.isCompleted) {
                onBytes(line(++seq).toByteArray())
                delay(1_000)
            }
            throw IOException()
        }
    }

    private val robotDevice = Device { "$it,${it * 1000},78,-1.25" }
    private val gloveDevice = Device { "$it,${it * 1000},F" }
    private val robotStore = MemoryStore(ScannedRobot("ROBOT-01", "AA"))
    private val gloveStore = MemoryStore(ScannedRobot("ELDIVEN", "BB"))

    private inner class Setup(scope: TestScope, scanner: RobotScanner = RobotScanner { flow { awaitCancellation() } }) {
        private val clock = { scope.testScheduler.currentTime }
        private val monitor = LinkMonitor()
        private val background = scope.backgroundScope
        val robot = RobotConnection(
            background, clock, scanner, robotStore,
            createSource = { kind ->
                if (kind == RobotSourceKind.BLE) {
                    BleRobotTelemetrySource({ robotDevice }, background, clock)
                } else {
                    FakeRobotTelemetrySource(background, clock, RobotFakeScenario.GAP)
                }
            },
        )
        val glove = ConnectionController(
            background, clock, scanner, gloveStore,
            robotSource = { MonitoredTelemetrySource(BleTelemetrySource(gloveDevice, background, clock), monitor) },
            fakeSource = { FakeTelemetrySource(background, clock, FakeScenario.NORMAL) },
        )
        private val viewModel = LiveTelemetryViewModel(robot.state, glove.state, monitor, clock)
        val live get() = viewModel.state.value

        init {
            background.launch { viewModel.state.collect {} }
            background.launch { robot.state.collect {} }
            scope.runCurrent()
        }
    }

    @Test
    fun ikisiBirlikte_robotKopunca_eldivenEtkilenmez_robotGeriGelir() = runTest(dispatcher) {
        val s = Setup(this)
        assertEquals(LiveTelemetryUiState(), s.live)
        s.robot.connect()
        s.glove.connect()
        advanceTimeBy(3_300)
        assertEquals(78, s.live.robot.batteryPct)
        assertEquals(-1.25f, s.live.robot.tiltDeg)
        assertEquals(RobotCommand.FORWARD, s.live.glove.telemetry.command)
        assertTrue(s.live.robot.link is LinkStatus.Connected && s.live.glove.link is LinkStatus.Connected)

        robotDevice.reachable = false
        robotDevice.drop.complete(Unit)
        advanceTimeBy(4_000)
        assertTrue(s.live.robot.link is LinkStatus.Reconnecting)
        assertEquals(1, s.live.robot.gapCount)
        assertTrue(s.live.robot.lastDataAgeMs!! > 2_000)
        assertTrue(s.live.glove.link is LinkStatus.Connected)
        assertEquals(0, s.live.glove.telemetry.stats?.gapCount)
        assertEquals(1_000L, s.live.glove.telemetry.stats?.meanIntervalMs)

        robotDevice.reachable = true
        robotDevice.drop = CompletableDeferred()
        advanceTimeBy(2_300)
        assertTrue(s.live.robot.link is LinkStatus.Connected)
        assertEquals(1, s.live.robot.gapCount)
    }

    @Test
    fun eldivenKopunca_yasiIlerler_robotEtkilenmez() = runTest(dispatcher) {
        val s = Setup(this)
        s.robot.connect()
        s.glove.connect()
        advanceTimeBy(1_300)
        gloveDevice.reachable = false
        gloveDevice.drop.complete(Unit)
        advanceTimeBy(5_000)
        assertTrue(s.live.glove.link is LinkStatus.Reconnecting)
        assertTrue(s.live.glove.lastDataAgeMs!! > 4_000)
        assertEquals(1, s.live.glove.telemetry.stats?.gapCount)
        assertEquals(0, s.live.robot.gapCount)

        s.glove.disconnect()
        advanceTimeBy(300)
        assertEquals(GlovePanelState(), s.live.glove)
        assertTrue(s.live.robot.link is LinkStatus.Connected)
    }

    @Test
    fun robotAramasi_yalnizRobotlariListeler_sonCihazAyriHatirlanir() = runTest(dispatcher) {
        robotStore.device = null
        val s = Setup(this) {
            flow {
                emit(ScannedRobot("ELDIVEN", "BB"))
                emit(ScannedRobot("ROBOT-01", "AA"))
                emit(ScannedRobot(null, "CC", hasTelemetryService = true))
                awaitCancellation()
            }
        }
        s.robot.startScan()
        advanceTimeBy(300)
        assertEquals(listOf("AA", "CC"), s.robot.state.value.devices.map { it.address })
        assertEquals("AA", s.robot.state.value.selectedAddress)
        s.robot.connect()
        advanceTimeBy(300)
        assertEquals(ScannedRobot("ROBOT-01", "AA"), robotStore.device)
        assertEquals("BB", gloveStore.device?.address)
    }

    @Test
    fun sahteRobot_kopmaSayilir_kesinceTemizlenir() = runTest(dispatcher) {
        val s = Setup(this)
        s.robot.selectSource(RobotSourceKind.FAKE_GAP)
        s.robot.connect()
        advanceTimeBy(17_000)
        assertEquals(1, s.live.robot.gapCount)
        assertEquals(3_000L, s.live.robot.longestGapMs)
        s.robot.disconnect()
        advanceTimeBy(300)
        assertEquals(RobotPanelState(), s.live.robot)
        assertNull(s.robot.state.value.telemetry)
    }
}
