package com.cdtp_project.first.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.cdtp_project.first.AppConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.IOException

/** @property hasTelemetryService yayınında telemetri servisi var; robot olduğu kesindir. */
data class ScannedRobot(
    val name: String?,
    val address: String,
    val hasTelemetryService: Boolean = false,
)

/**
 * Yakındaki BLE cihazlarını arar. Robot servis UUID'sini yayınlamıyor olabilir; bu yüzden adı
 * olan her cihaz bildirilir, süzme yapılmaz.
 * Akış toplandığı sürece tarama sürer.
 */
fun interface RobotScanner {
    /** Tarama başlatılamazsa akış [IOException] ile biter. */
    fun scan(): Flow<ScannedRobot>
}

/** Telefonun BLE'ye hazır olması için gerekenler ve tarama. */
class BleScanner(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
    private val config: ProtocolConfig = AppConfig.protocol,
) : RobotScanner {

    val bluetoothOn: Boolean get() = adapter?.isEnabled == true

    fun hasPermissions(): Boolean = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Android 11 ve altında konum servisi kapalıysa tarama sessizce sonuç vermez. */
    fun locationReady(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(LocationManager::class.java) ?: return true
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    @SuppressLint("MissingPermission") // İzin arayüzde, taramadan önce istenir.
    override fun scan(): Flow<ScannedRobot> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner ?: throw IOException("Bluetooth kapalı")
        val service = ParcelUuid.fromString(config.bleServiceUuid)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: result.device.name
                val isRobot = result.scanRecord?.serviceUuids.orEmpty().contains(service)
                if (name != null || isRobot) {
                    trySend(ScannedRobot(name, result.device.address, isRobot))
                }
            }

            override fun onScanFailed(errorCode: Int) {
                close(IOException("Tarama hatası: $errorCode"))
            }
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, callback)
        awaitClose { if (bluetoothOn) scanner.stopScan(callback) }
    }

    companion object {
        val REQUIRED_PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }
}
