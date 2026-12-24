package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Robotun BLE bağlantısı. Her deneme [openLink] ile kendi `BluetoothGatt`'ını açar ve kapatır;
 * eldivenin bağlantısıyla ortak durumu yoktur. [disconnect] çağrılana kadar yeniden bağlanır.
 */
class BleRobotTelemetrySource(
    private val openLink: (address: String) -> BleLink,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val config: RobotBleConfig = AppConfig.robotBle,
    private val parser: RobotTelemetryParser = RobotTelemetryParser(config),
) : RobotTelemetrySource {

    private val _telemetry = MutableSharedFlow<RobotTelemetry>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val _link = MutableStateFlow<LinkState>(LinkState.Disconnected)
    private val _malformedCount = MutableStateFlow(0)
    private var job: Job? = null

    override val telemetry = _telemetry.asSharedFlow()
    override val link = _link.asStateFlow()
    override val malformedCount = _malformedCount.asStateFlow()

    override suspend fun connect(address: String) {
        disconnect()
        _malformedCount.value = 0
        _link.value = LinkState.Connecting
        job = scope.launch {
            var failures = 0
            while (isActive) {
                try {
                    openLink(address).stream(
                        onReady = {
                            failures = 0
                            _link.value = LinkState.Connected
                        },
                        onBytes = ::onNotification,
                    )
                } catch (_: IOException) {
                    // Bağlantı yok veya koptu: aşağıda yeniden denenir.
                }
                val wait = config.reconnectDelaysMs[failures.coerceAtMost(config.reconnectDelaysMs.lastIndex)]
                failures++
                _link.value = LinkState.Reconnecting(failures)
                delay(wait)
            }
        }
    }

    override suspend fun disconnect() {
        job?.cancelAndJoin()
        job = null
        _link.value = LinkState.Disconnected
    }

    private fun onNotification(bytes: ByteArray) {
        val parsed = parser.parse(String(bytes, Charsets.US_ASCII), clock())
        if (parsed == null) _malformedCount.update { it + 1 } else _telemetry.tryEmit(parsed)
    }
}
