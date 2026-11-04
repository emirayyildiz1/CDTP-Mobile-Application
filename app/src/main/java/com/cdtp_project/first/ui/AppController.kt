package com.cdtp_project.first.ui

import com.cdtp_project.first.evaluation.TaskType
import com.cdtp_project.first.telemetry.ConnectionState
import com.cdtp_project.first.telemetry.ConnectionStats
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.MonotonicClock
import com.cdtp_project.first.telemetry.TelemetryMonitor
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.telemetry.TelemetrySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Screen { Connection, TaskSelection, Live, Result }

/** Bir test bittiğinde ekrana gelen özet. Geçti/kaldı değerlendirmesi sonraki haftalarda. */
data class TestResult(
    val task: TaskType,
    val durationMs: Long,
    val lastSample: TelemetrySample?,
    val stats: ConnectionStats,
)

data class UiState(
    val screen: Screen = Screen.Connection,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val latestSample: TelemetrySample? = null,
    val stats: ConnectionStats = ConnectionStats(),
    val parseErrorCount: Long = 0,
    val selectedTask: TaskType? = null,
    val isTestRunning: Boolean = false,
    val elapsedMs: Long = 0,
    val lastResult: TestResult? = null,
)

/**
 * Ekran akışı ve test sayacı. Android'e bağımlı değildir; birim testte sanal zamanla sınanır.
 * [MainViewModel] bunu viewModelScope ile sarar.
 */
class AppController(
    private val scope: CoroutineScope,
    private val clock: MonotonicClock,
    private val sourceFactory: () -> TelemetrySource = { FakeTelemetrySource() },
    private val timerTickMs: Long = 100L,
) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var connectionJob: Job? = null
    private var timerJob: Job? = null
    private var testStartMs = 0L

    // --- Bağlantı ---

    fun connect() {
        if (connectionJob?.isActive == true) return
        val source = sourceFactory()
        val monitor = TelemetryMonitor(source, clock)
        connectionJob = scope.launch {
            val observer = launch {
                combine(
                    source.connectionState,
                    monitor.latestSample,
                    monitor.stats,
                    source.parseErrorCount,
                ) { conn, sample, stats, errors ->
                    _state.update {
                        it.copy(connectionState = conn, latestSample = sample, stats = stats, parseErrorCount = errors)
                    }
                }.collect {}
            }
            try {
                monitor.run()
            } finally {
                observer.cancel()
                _state.update { it.copy(connectionState = ConnectionState.Disconnected) }
            }
        }
    }

    fun disconnect() {
        connectionJob?.cancel()
        connectionJob = null
    }

    // --- Navigasyon ---

    fun goToTaskSelection() = setScreen(Screen.TaskSelection)

    fun selectTask(task: TaskType) {
        _state.update { it.copy(selectedTask = task, screen = Screen.Live, elapsedMs = 0) }
    }

    fun newTest() {
        _state.update { it.copy(screen = Screen.TaskSelection, elapsedMs = 0) }
    }

    /** Sistem geri tuşu. Test sürerken etkisizdir. */
    fun back() {
        val s = _state.value
        if (s.isTestRunning) return
        when (s.screen) {
            Screen.Connection -> Unit
            Screen.TaskSelection -> setScreen(Screen.Connection)
            Screen.Live, Screen.Result -> setScreen(Screen.TaskSelection)
        }
    }

    // --- Test ---

    fun startTest() {
        val s = _state.value
        if (s.isTestRunning || s.selectedTask == null) return
        testStartMs = clock.nowMs()
        _state.update { it.copy(isTestRunning = true, elapsedMs = 0, lastResult = null) }
        timerJob = scope.launch {
            while (true) {
                delay(timerTickMs)
                _state.update { it.copy(elapsedMs = clock.nowMs() - testStartMs) }
            }
        }
    }

    fun stopTest() {
        val s = _state.value
        if (!s.isTestRunning) return
        timerJob?.cancel()
        timerJob = null
        val duration = clock.nowMs() - testStartMs
        _state.update {
            it.copy(
                isTestRunning = false,
                elapsedMs = duration,
                screen = Screen.Result,
                lastResult = TestResult(
                    task = it.selectedTask!!,
                    durationMs = duration,
                    lastSample = it.latestSample,
                    stats = it.stats,
                ),
            )
        }
    }

    private fun setScreen(screen: Screen) = _state.update { it.copy(screen = screen) }
}
