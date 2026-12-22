package com.cdtp_project.first.ui.navigation

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.cdtp_project.first.telemetry.BleScanner
import com.cdtp_project.first.ui.model.ConnectionProblem

/**
 * İzin ve Bluetooth hazırsa verilen eylemi çalıştırır; değilse önce onları ister.
 * Kullanıcı reddederse nedeni [onProblem] ile bildirilir.
 */
@Composable
fun rememberBluetoothGate(
    scanner: BleScanner,
    onProblem: (ConnectionProblem) -> Unit,
): (action: () -> Unit) -> Unit {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun runPending() {
        pending?.invoke()
        pending = null
    }

    val enableBluetooth = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (scanner.bluetoothOn) runPending() else onProblem(ConnectionProblem.BLUETOOTH_OFF)
    }

    fun ensureBluetoothOn() {
        if (scanner.bluetoothOn) {
            runPending()
        } else {
            enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }

    val requestPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (scanner.hasPermissions()) ensureBluetoothOn() else onProblem(ConnectionProblem.PERMISSION_DENIED)
    }

    return { action ->
        pending = action
        if (scanner.hasPermissions()) {
            ensureBluetoothOn()
        } else {
            requestPermissions.launch(BleScanner.REQUIRED_PERMISSIONS)
        }
    }
}
