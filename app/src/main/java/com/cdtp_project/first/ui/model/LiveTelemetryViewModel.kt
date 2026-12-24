package com.cdtp_project.first.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cdtp_project.first.telemetry.LinkMonitor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

data class RobotPanelState(
    val link: LinkStatus = LinkStatus.Disconnected,
    val lastDataAgeMs: Long? = null,
    val batteryPct: Int? = null,
    val tiltDeg: Float? = null,
    val gapCount: Int = 0,
    val longestGapMs: Long = 0,
)

data class GlovePanelState(
    val link: LinkStatus = LinkStatus.Disconnected,
    val lastDataAgeMs: Long? = null,
    /** Eldivenin bugün gösterdiği alanlar, aynı anlam ve birimlerle. */
    val telemetry: TelemetryReadout = TelemetryReadout(),
    val malformedLine: String? = null,
)

data class LiveTelemetryUiState(
    val robot: RobotPanelState = RobotPanelState(),
    val glove: GlovePanelState = GlovePanelState(),
)

/** İki bağımsız bağlantıyı ortak ekranın tek durumunda birleştirir; bağlantıları yönetmez. */
class LiveTelemetryViewModel(
    robot: StateFlow<RobotConnectionUiState>,
    glove: StateFlow<ConnectionUiState>,
    private val gloveMonitor: LinkMonitor,
    private val clock: () -> Long,
) : ViewModel() {

    // Eldiven durumu yeniden bağlanırken yenilenmez; kopma süresi ilerlesin diye ayrı tik gerekir.
    private val ticks = flow {
        while (true) {
            emit(Unit)
            delay(REFRESH_MS)
        }
    }

    val state: StateFlow<LiveTelemetryUiState> =
        combine(robot, glove, ticks) { r, g, _ -> LiveTelemetryUiState(robotPanel(r), glovePanel(g)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LiveTelemetryUiState())

    private fun robotPanel(r: RobotConnectionUiState) = RobotPanelState(
        link = r.link,
        lastDataAgeMs = r.lastDataAgeMs,
        batteryPct = r.telemetry?.batteryPct,
        tiltDeg = r.telemetry?.tiltDeg,
        gapCount = r.stats?.gapCount ?: 0,
        longestGapMs = r.stats?.longestGapMs ?: 0,
    )

    private fun glovePanel(g: ConnectionUiState): GlovePanelState {
        if (g.link == LinkStatus.Disconnected) return GlovePanelState()
        val now = clock()
        val age = gloveMonitor.lastDataAgeMs(now)
        return GlovePanelState(
            link = g.link,
            lastDataAgeMs = age,
            telemetry = g.telemetry.copy(lastDataAgeMs = age, stats = gloveMonitor.stats(now)),
            malformedLine = g.malformedLine,
        )
    }

    private companion object {
        const val REFRESH_MS = 200L
    }
}
