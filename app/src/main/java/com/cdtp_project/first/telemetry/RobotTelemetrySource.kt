package com.cdtp_project.first.telemetry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class DeviceRole { ROBOT, GLOVE }

sealed interface LinkState {
    data object Disconnected : LinkState
    data object Connecting : LinkState
    data object Connected : LinkState
    data class Reconnecting(val attempt: Int) : LinkState
}

/**
 * Robot telemetri kaynağı. Tek yönlüdür: robota hiçbir şey gönderilmez.
 *
 * prompt.md 6.2'den iki fark: [connect] `BluetoothDevice` yerine adres alır (sahte kaynak
 * Bluetooth'suz, sınıflar JVM testinde çalışsın diye) ve bozuk bildirimler [malformedCount]'ta sayılır.
 */
interface RobotTelemetrySource {
    val telemetry: Flow<RobotTelemetry>
    val link: StateFlow<LinkState>

    /** Son [connect]'ten beri atlanan bozuk bildirim sayısı. */
    val malformedCount: StateFlow<Int>

    suspend fun connect(address: String)
    suspend fun disconnect()
}
