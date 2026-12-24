package com.cdtp_project.first

import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.SystemClock
import com.cdtp_project.first.devtools.DeveloperMode
import com.cdtp_project.first.telemetry.BleRobotTelemetrySource
import com.cdtp_project.first.telemetry.BleScanner
import com.cdtp_project.first.telemetry.BleTelemetrySource
import com.cdtp_project.first.telemetry.FakeRobotTelemetrySource
import com.cdtp_project.first.telemetry.FakeScenario
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.GattLink
import com.cdtp_project.first.telemetry.LinkMonitor
import com.cdtp_project.first.telemetry.MonitoredTelemetrySource
import com.cdtp_project.first.telemetry.PrefsLastRobotStore
import com.cdtp_project.first.telemetry.PrefsRobotDeviceStore
import com.cdtp_project.first.telemetry.RobotFakeScenario
import com.cdtp_project.first.ui.model.ConnectionController
import com.cdtp_project.first.ui.model.LiveTelemetryViewModel
import com.cdtp_project.first.ui.model.RobotConnection
import com.cdtp_project.first.ui.model.RobotSourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Elle bağımlılık enjeksiyonu: uygulama ömrü boyunca yaşayan nesneler burada kurulur. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = SystemClock::elapsedRealtime
    private val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter

    val developerMode = DeveloperMode(requiredTaps = AppConfig.DEV_UNLOCK_TAPS)
    val bleScanner = BleScanner(context, bluetooth)
    private val gloveMonitor = LinkMonitor()

    /** Eldiven bağlantısı. */
    val connection = ConnectionController(
        scope = scope,
        clock = clock,
        scanner = bleScanner,
        lastRobot = PrefsLastRobotStore(context),
        robotSource = { address ->
            MonitoredTelemetrySource(
                BleTelemetrySource(GattLink(context, bluetooth, address), scope, clock),
                gloveMonitor,
            )
        },
        // Senaryo seçimi Geliştirici ekranıyla (adım 12) gelecek.
        fakeSource = {
            MonitoredTelemetrySource(FakeTelemetrySource(scope, clock, FakeScenario.NORMAL), gloveMonitor)
        },
    )

    /** Robot bağlantısı; eldiveninkinden bağımsız, kendi GATT bağlantısı vardır. */
    val robot = RobotConnection(
        scope = scope,
        clock = clock,
        scanner = BleScanner(context, bluetooth, AppConfig.robotBle.gattConfig()),
        store = PrefsRobotDeviceStore(context),
        createSource = { kind ->
            when (kind) {
                RobotSourceKind.BLE -> BleRobotTelemetrySource(
                    openLink = { GattLink(context, bluetooth, it, AppConfig.robotBle.gattConfig()) },
                    scope = scope,
                    clock = clock,
                )
                RobotSourceKind.FAKE_NORMAL -> FakeRobotTelemetrySource(scope, clock, RobotFakeScenario.NORMAL)
                RobotSourceKind.FAKE_GAP -> FakeRobotTelemetrySource(scope, clock, RobotFakeScenario.GAP)
            }
        },
    )

    fun liveTelemetryViewModel() = LiveTelemetryViewModel(robot.state, connection.state, gloveMonitor, clock)

    fun closeConnections() {
        connection.disconnect()
        robot.disconnect()
    }
}

class CdtpApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
