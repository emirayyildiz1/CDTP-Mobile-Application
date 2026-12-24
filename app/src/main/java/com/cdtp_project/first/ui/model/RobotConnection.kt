package com.cdtp_project.first.ui.model

import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.telemetry.LastRobotStore
import com.cdtp_project.first.telemetry.LinkMonitor
import com.cdtp_project.first.telemetry.LinkState
import com.cdtp_project.first.telemetry.RobotBleConfig
import com.cdtp_project.first.telemetry.RobotScanner
import com.cdtp_project.first.telemetry.RobotTelemetry
import com.cdtp_project.first.telemetry.RobotTelemetrySource
import com.cdtp_project.first.telemetry.ScannedRobot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Robot verisinin kaynağı; sahte olanlar yalnız geliştirici modunda seçilir. */
enum class RobotSourceKind { BLE, FAKE_NORMAL, FAKE_GAP }

data class RobotConnectionUiState(
    val link: LinkStatus = LinkStatus.Disconnected,
    val source: RobotSourceKind = RobotSourceKind.BLE,
    val devices: List<RobotDevice> = emptyList(),
    val scan: ScanState = ScanState.NOT_STARTED,
    val selectedAddress: String? = null,
    val problem: ConnectionProblem? = null,
    val telemetry: RobotTelemetry? = null,
    val lastDataAgeMs: Long? = null,
    /** Bağlantı yoksa `null`. */
    val stats: LinkStats? = null,
)

/**
 * Robot bağlantısını yönetir. Eldivenin [ConnectionController]'ından tamamen bağımsızdır; ikisi
 * aynı anda bağlı kalabilir. İzin ve Bluetooth isteği arayüzün işidir.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RobotConnection(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val scanner: RobotScanner,
    private val store: LastRobotStore,
    private val createSource: (RobotSourceKind) -> RobotTelemetrySource,
    private val config: RobotBleConfig = AppConfig.robotBle,
    private val scanDurationMs: Long = AppConfig.protocol.scanDurationMs,
) {
    private data class Model(
        val source: RobotSourceKind = RobotSourceKind.BLE,
        val devices: List<RobotDevice> = emptyList(),
        val scan: ScanState = ScanState.NOT_STARTED,
        val selectedAddress: String? = null,
        val problem: ConnectionProblem? = null,
        val link: LinkState = LinkState.Disconnected,
        val deviceName: String = "",
        val telemetry: RobotTelemetry? = null,
        val malformedCount: Int = 0,
    )

    private val monitor = LinkMonitor()
    private val model = MutableStateFlow(
        store.load().let { last ->
            Model(
                devices = listOfNotNull(last?.let { RobotDevice(it.name, it.address, lastUsed = true, isRobot = true) }),
                selectedAddress = last?.address,
            )
        },
    )

    /** Bağlantı açıkken veri yaşı ve kopma süresi ilerlesin diye düzenli yenilenir. */
    val state: StateFlow<RobotConnectionUiState> = model.flatMapLatest { m ->
        if (m.link == LinkState.Disconnected) {
            flowOf(m.toUi())
        } else {
            flow {
                while (true) {
                    emit(m.toUi())
                    delay(AGE_REFRESH_MS)
                }
            }
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(), model.value.toUi())

    // Bağlan / kes istekleri sırayla işlenir; aynı anda tek kaynak çalışır.
    private val mutex = Mutex()
    private var active: RobotTelemetrySource? = null
    private var collectors: Job? = null
    private var scanJob: Job? = null

    fun selectSource(kind: RobotSourceKind) {
        if (model.value.source == kind) return
        scanJob?.cancel()
        model.update { it.copy(source = kind, problem = null) }
        disconnect()
    }

    fun selectDevice(address: String) = model.update { it.copy(selectedAddress = address) }

    fun reportProblem(problem: ConnectionProblem) = model.update { it.copy(problem = problem) }

    fun startScan() {
        if (scanJob?.isActive == true) return
        model.update { m ->
            m.copy(devices = m.devices.filter { it.lastUsed }, scan = ScanState.SCANNING, problem = null)
        }
        scanJob = scope.launch {
            try {
                withTimeoutOrNull(scanDurationMs) {
                    scanner.scan().collect { if (config.isRobot(it)) addDevice(it) }
                }
            } catch (_: IOException) {
                reportProblem(ConnectionProblem.SCAN_FAILED)
            } finally {
                model.update { it.copy(scan = ScanState.FINISHED) }
            }
        }
    }

    private fun addDevice(found: ScannedRobot) = model.update { m ->
        val known = m.devices.find { it.address == found.address }
        val device = RobotDevice(found.name ?: known?.name, found.address, known?.lastUsed == true, isRobot = true)
        m.copy(
            devices = if (known == null) m.devices + device else m.devices.map { if (it === known) device else it },
            selectedAddress = m.selectedAddress ?: found.address,
        )
    }

    fun connect() {
        val m = model.value
        val device = m.devices.find { it.address == m.selectedAddress }.takeIf { m.source == RobotSourceKind.BLE }
        if (m.source == RobotSourceKind.BLE && device == null) return
        scanJob?.cancel()
        scope.launch {
            mutex.withLock {
                closeActive()
                device?.let { store.save(ScannedRobot(it.name, it.address)) }
                monitor.reset()
                model.update { current ->
                    current.copy(
                        deviceName = device?.label ?: FAKE_NAME,
                        devices = if (device == null) {
                            current.devices
                        } else {
                            current.devices.map { it.copy(lastUsed = it.address == device.address) }
                        },
                        problem = null,
                    )
                }
                val source = createSource(m.source)
                active = source
                // UNDISPATCHED: abonelik connect()'ten önce kurulur, ilk bildirim kaybolmaz.
                collectors = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    launch(start = CoroutineStart.UNDISPATCHED) { source.telemetry.collect(::onTelemetry) }
                    launch { source.link.collect { l -> model.update { it.copy(link = l) } } }
                    launch { source.malformedCount.collect { n -> model.update { it.copy(malformedCount = n) } } }
                }
                source.connect(device?.address.orEmpty())
            }
        }
    }

    fun disconnect() {
        scope.launch { mutex.withLock { closeActive() } }
    }

    private suspend fun closeActive() {
        active?.disconnect()
        active = null
        collectors?.cancelAndJoin()
        collectors = null
        model.update { it.copy(link = LinkState.Disconnected, telemetry = null, malformedCount = 0) }
    }

    private fun onTelemetry(t: RobotTelemetry) {
        monitor.onValid(t.seq, t.receivedAtElapsedMs)
        model.update { it.copy(telemetry = t) }
    }

    private fun Model.toUi(): RobotConnectionUiState {
        val now = clock()
        val open = link != LinkState.Disconnected
        val age = if (open) monitor.lastDataAgeMs(now) else null
        return RobotConnectionUiState(
            link = when (link) {
                LinkState.Disconnected -> LinkStatus.Disconnected
                LinkState.Connecting -> LinkStatus.Connecting
                LinkState.Connected -> LinkStatus.Connected(deviceName, age)
                is LinkState.Reconnecting -> LinkStatus.Reconnecting(link.attempt)
            },
            source = source,
            devices = devices,
            scan = scan,
            selectedAddress = selectedAddress,
            problem = problem,
            telemetry = telemetry,
            lastDataAgeMs = age,
            stats = if (open) monitor.stats(now).copy(malformedLines = malformedCount) else null,
        )
    }

    private companion object {
        const val AGE_REFRESH_MS = 200L
        const val FAKE_NAME = "Sahte veri"
    }
}
