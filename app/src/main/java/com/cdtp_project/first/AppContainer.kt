package com.cdtp_project.first

import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.SystemClock
import com.cdtp_project.first.devtools.DeveloperMode
import com.cdtp_project.first.telemetry.BleScanner
import com.cdtp_project.first.telemetry.BleTelemetrySource
import com.cdtp_project.first.telemetry.FakeScenario
import com.cdtp_project.first.telemetry.FakeTelemetrySource
import com.cdtp_project.first.telemetry.GattLink
import com.cdtp_project.first.telemetry.PrefsLastRobotStore
import com.cdtp_project.first.ui.model.ConnectionController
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
    val connection = ConnectionController(
        scope = scope,
        clock = clock,
        scanner = bleScanner,
        lastRobot = PrefsLastRobotStore(context),
        robotSource = { address -> BleTelemetrySource(GattLink(context, bluetooth, address), scope, clock) },
        // Senaryo seçimi Geliştirici ekranıyla (adım 12) gelecek.
        fakeSource = { FakeTelemetrySource(scope, clock, FakeScenario.NORMAL) },
    )
}

class CdtpApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
