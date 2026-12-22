package com.cdtp_project.first.telemetry

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.cdtp_project.first.AppConfig
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

/**
 * Android GATT istemcisi. Yalnız telemetri bildirimlerine abone olur; karakteristiğe hiçbir şey
 * yazmaz (G-15). Bluetooth izni arayüzde, bağlanmadan önce istenir.
 */
@SuppressLint("MissingPermission")
class GattLink(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
    private val address: String,
    private val config: ProtocolConfig = AppConfig.protocol,
) : BleLink {

    private sealed interface Event {
        data object Connected : Event
        data object MtuDone : Event
        data class ServicesDiscovered(val ok: Boolean) : Event
        data class Subscribed(val ok: Boolean) : Event
        class Data(val bytes: ByteArray) : Event
        data class Closed(val status: Int) : Event
    }

    override suspend fun stream(onReady: () -> Unit, onBytes: (ByteArray) -> Unit) {
        if (adapter?.isEnabled != true) throw IOException("Bluetooth kapalı")
        val events = Channel<Event>(Channel.UNLIMITED)
        val gatt = adapter.getRemoteDevice(address)
            .connectGatt(context, false, Callback(events), BluetoothDevice.TRANSPORT_LE)
            ?: throw IOException("GATT açılamadı")
        try {
            withTimeoutOrNull(config.connectTimeoutMs) { subscribe(gatt, events, onBytes) }
                ?: throw IOException("Bağlantı zaman aşımı")
            onReady()
            while (true) {
                val event = withTimeoutOrNull(ADAPTER_CHECK_MS) { events.receive() }
                when (event) {
                    is Event.Data -> onBytes(event.bytes)
                    is Event.Closed -> throw IOException("Bağlantı koptu: ${event.status}")
                    // Bluetooth kapatılınca Android kopmayı her zaman bildirmez.
                    null -> if (!adapter.isEnabled) throw IOException("Bluetooth kapandı")
                    else -> Unit
                }
            }
        } finally {
            gatt.disconnect()
            gatt.close()
        }
    }

    /** Android aynı anda tek GATT işlemi yürütür; her adım öncekinin yanıtını bekler. */
    private suspend fun subscribe(
        gatt: BluetoothGatt,
        events: Channel<Event>,
        onBytes: (ByteArray) -> Unit,
    ) {
        events.await<Event.Connected>(onBytes)
        // MTU isteği reddedilirse küçük parçalarla devam edilir.
        if (gatt.requestMtu(config.bleMtu)) events.await<Event.MtuDone>(onBytes)
        if (!gatt.discoverServices() || !events.await<Event.ServicesDiscovered>(onBytes).ok) {
            throw IOException("Servisler okunamadı")
        }
        val telemetry = gatt.findTelemetry()
        val cccd = telemetry?.getDescriptor(CCCD)
            ?: throw IOException("Telemetri servisi yok")
        if (!gatt.setCharacteristicNotification(telemetry, true) ||
            !gatt.enableNotifications(telemetry, cccd) ||
            !events.await<Event.Subscribed>(onBytes).ok
        ) {
            throw IOException("Telemetriye abone olunamadı")
        }
    }

    /** İstenen yanıtı bekler; bu sırada gelen telemetriyi kaybetmez. */
    private suspend inline fun <reified T : Event> Channel<Event>.await(
        onBytes: (ByteArray) -> Unit,
    ): T {
        while (true) {
            when (val event = receive()) {
                is T -> return event
                is Event.Closed -> throw IOException("Bağlanılamadı: ${event.status}")
                is Event.Data -> onBytes(event.bytes)
                else -> Unit
            }
        }
    }

    /**
     * Yapılandırılmış karakteristik; yoksa robotun bildirim gönderen TEK özel karakteristiği.
     * Birden çok aday varsa tahmin edilmez, `null` döner.
     */
    private fun BluetoothGatt.findTelemetry(): BluetoothGattCharacteristic? =
        getService(UUID.fromString(config.bleServiceUuid))
            ?.getCharacteristic(UUID.fromString(config.bleTelemetryUuid))
            ?: services
                .filterNot { it.uuid in STANDARD_SERVICES }
                .flatMap { it.characteristics }
                .filter { it.properties and (NOTIFY or INDICATE) != 0 }
                .singleOrNull()

    private fun BluetoothGatt.enableNotifications(
        telemetry: BluetoothGattCharacteristic,
        cccd: BluetoothGattDescriptor,
    ): Boolean {
        val value = if (telemetry.properties and NOTIFY != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.setValue(value) && writeDescriptor(cccd)
        }
    }

    private class Callback(private val events: Channel<Event>) : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val connected = status == BluetoothGatt.GATT_SUCCESS &&
                newState == BluetoothProfile.STATE_CONNECTED
            events.trySend(if (connected) Event.Connected else Event.Closed(status))
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            events.trySend(Event.MtuDone)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            events.trySend(Event.ServicesDiscovered(status == BluetoothGatt.GATT_SUCCESS))
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            events.trySend(Event.Subscribed(status == BluetoothGatt.GATT_SUCCESS))
        }

        // Android 13+
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            events.trySend(Event.Data(value))
        }

        // Android 12 ve altı. Sonraki bildirim değerin üzerine yazdığı için kopyası alınır.
        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            characteristic.value?.let { events.trySend(Event.Data(it.copyOf())) }
        }
    }

    private companion object {
        /** Bluetooth standardında bildirim ayarı tanımlayıcısı. */
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        /** Her cihazda bulunabilen, telemetri taşımayan servisler: GAP, GATT, pil. */
        val STANDARD_SERVICES = listOf("1800", "1801", "180f")
            .map { UUID.fromString("0000$it-0000-1000-8000-00805f9b34fb") }
        const val NOTIFY = BluetoothGattCharacteristic.PROPERTY_NOTIFY
        const val INDICATE = BluetoothGattCharacteristic.PROPERTY_INDICATE
        const val ADAPTER_CHECK_MS = 1_000L
    }
}
