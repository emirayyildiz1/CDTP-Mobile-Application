package com.cdtp_project.first.ui.model

import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.telemetry.ConnectionState
import com.cdtp_project.first.telemetry.LastRobotStore
import com.cdtp_project.first.telemetry.ParseResult
import com.cdtp_project.first.telemetry.ReceivedLine
import com.cdtp_project.first.telemetry.RobotScanner
import com.cdtp_project.first.telemetry.ScannedRobot
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.telemetry.TelemetrySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Seçilen telemetri kaynağını yönetir ve ekranların bağlantı durumunu üretir. Uygulama ömrü
 * boyunca yaşar; ekran değişince veya telefon dönünce bağlantı kopmaz.
 *
 * İzin ve Bluetooth açma isteği arayüzün işidir; [startScan] ve [connect] bunlardan sonra çağrılır.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionController(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val scanner: RobotScanner,
    private val lastRobot: LastRobotStore,
    private val robotSource: (address: String) -> TelemetrySource,
    private val fakeSource: () -> TelemetrySource,
    private val scanDurationMs: Long = AppConfig.protocol.scanDurationMs,
) {
    private data class Model(
        val kind: SourceKind = SourceKind.ROBOT_BLUETOOTH,
        val robots: List<RobotDevice> = emptyList(),
        val scan: ScanState = ScanState.NOT_STARTED,
        val selectedAddress: String? = null,
        val problem: ConnectionProblem? = null,
        val connection: ConnectionState = ConnectionState.Disconnected,
        val deviceName: String = "",
        val sample: TelemetrySample? = null,
        val malformedLine: String? = null,
    )

    private val model = MutableStateFlow(
        lastRobot.load().let { last ->
            Model(
                robots = listOfNotNull(last?.let { RobotDevice(it.name, it.address, lastUsed = true) }),
                selectedAddress = last?.address,
            )
        },
    )

    /** Bağlıyken "son veri" yaşı ilerlesin diye düzenli yenilenir. */
    val state: StateFlow<ConnectionUiState> = model.flatMapLatest { m ->
        if (m.connection == ConnectionState.Connected) {
            flow {
                while (true) {
                    emit(m.toUi())
                    delay(AGE_REFRESH_MS)
                }
            }
        } else {
            flowOf(m.toUi())
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(), model.value.toUi())

    // Bağlan / kes / kaynak değiştir istekleri sırayla işlenir; iki kaynak birlikte çalışmaz.
    private val mutex = Mutex()
    private var active: TelemetrySource? = null
    private var collectors: Job? = null
    private var scanJob: Job? = null

    fun selectSource(kind: SourceKind) {
        if (model.value.kind == kind) return
        stopScan()
        model.update { it.copy(kind = kind, problem = null) }
        disconnect()
    }

    fun selectDevice(address: String) = model.update { it.copy(selectedAddress = address) }

    fun reportProblem(problem: ConnectionProblem) = model.update { it.copy(problem = problem) }

    fun startScan() {
        if (scanJob?.isActive == true) return
        model.update { m ->
            m.copy(
                robots = m.robots.filter { it.lastUsed },
                scan = ScanState.SCANNING,
                problem = null,
            )
        }
        scanJob = scope.launch {
            try {
                withTimeoutOrNull(scanDurationMs) { scanner.scan().collect(::addRobot) }
            } catch (_: IOException) {
                reportProblem(ConnectionProblem.SCAN_FAILED)
            } finally {
                model.update { it.copy(scan = ScanState.FINISHED) }
            }
        }
    }

    private fun stopScan() {
        scanJob?.cancel()
    }

    private fun addRobot(robot: ScannedRobot) = model.update { m ->
        val known = m.robots.find { it.address == robot.address }
        val device = RobotDevice(
            name = robot.name ?: known?.name,
            address = robot.address,
            lastUsed = known?.lastUsed == true,
            isRobot = robot.hasTelemetryService || known?.isRobot == true,
        )
        m.copy(
            robots = if (known == null) m.robots + device else m.robots.map { if (it === known) device else it },
            // Robot olduğu kesin değilse seçim kullanıcıya bırakılır.
            selectedAddress = m.selectedAddress ?: robot.address.takeIf { device.isRobot },
        )
    }

    fun connect() {
        val m = model.value
        val robot = m.robots.find { it.address == m.selectedAddress }
        if (m.kind == SourceKind.ROBOT_BLUETOOTH && robot == null) return
        stopScan()
        scope.launch {
            mutex.withLock {
                closeActive()
                val source: TelemetrySource
                if (m.kind == SourceKind.FAKE) {
                    source = fakeSource()
                } else {
                    source = robotSource(robot!!.address)
                    lastRobot.save(ScannedRobot(robot.name, robot.address))
                }
                model.update { current ->
                    current.copy(
                        deviceName = if (m.kind == SourceKind.FAKE) FAKE_NAME else robot!!.label,
                        robots = if (m.kind == SourceKind.FAKE) {
                            current.robots
                        } else {
                            current.robots.map { it.copy(lastUsed = it.address == robot!!.address) }
                        },
                        problem = null,
                        sample = null,
                        malformedLine = null,
                    )
                }
                active = source
                // UNDISPATCHED: abonelik start()'tan önce kurulur, ilk satır kaybolmaz.
                collectors = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    launch(start = CoroutineStart.UNDISPATCHED) { source.lines.collect(::onLine) }
                    launch { source.connection.collect { c -> model.update { it.copy(connection = c) } } }
                }
                source.start()
            }
        }
    }

    fun disconnect() {
        scope.launch { mutex.withLock { closeActive() } }
    }

    private suspend fun closeActive() {
        active?.stop()
        active = null
        collectors?.cancelAndJoin()
        collectors = null
        model.update { it.copy(connection = ConnectionState.Disconnected, sample = null, malformedLine = null) }
    }

    private fun onLine(line: ReceivedLine) = model.update {
        when (val result = line.result) {
            is ParseResult.Ok -> it.copy(sample = result.sample, malformedLine = null)
            is ParseResult.Malformed -> it.copy(malformedLine = result.line)
        }
    }

    private fun Model.toUi(): ConnectionUiState {
        // Bağlantı istatistikleri LinkMonitor'la (adım 4) gelecek; o zamana kadar "--" görünür.
        val readout = TelemetryReadout.from(sample, clock(), stats = null)
        return ConnectionUiState(
            link = when (connection) {
                ConnectionState.Disconnected -> LinkStatus.Disconnected
                ConnectionState.Connecting -> LinkStatus.Connecting
                is ConnectionState.Reconnecting -> LinkStatus.Reconnecting(connection.attempt)
                ConnectionState.Connected -> LinkStatus.Connected(deviceName, readout.lastDataAgeMs)
            },
            source = kind,
            devices = robots,
            scan = scan,
            selectedAddress = selectedAddress,
            problem = problem,
            telemetry = readout,
            malformedLine = malformedLine,
        )
    }

    private companion object {
        const val AGE_REFRESH_MS = 200L
        const val FAKE_NAME = "Sahte veri"
    }
}
