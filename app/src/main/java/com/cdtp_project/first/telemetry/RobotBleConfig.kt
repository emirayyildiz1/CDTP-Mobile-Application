package com.cdtp_project.first.telemetry

/**
 * Robotun BLE protokolü (prompt.md bölüm 4). Eldivenin ayarları [ProtocolConfig]'tedir.
 * Satır biçimi: `seq,t_ms,battery_pct,tilt_deg`.
 */
data class RobotBleConfig(
    /** Adı bununla başlayan cihaz robot sayılır. */
    val namePrefix: String = "ROBOT",
    /** YER TUTUCU: robot tarafı gerçek UUID'yi verince değiştirilecek (ROBOT_SERVICE_UUID). */
    val serviceUuid: String = "ddb1149a-02e1-4c01-a58a-c5d5906cc693",
    /** YER TUTUCU: robot tarafı gerçek UUID'yi verince değiştirilecek (ROBOT_TELEMETRY_CHAR_UUID). */
    val telemetryUuid: String = "508baf49-0b22-4984-9520-18ec60f99b86",
    /** Yeniden bağlanma beklemeleri; son değer sonraki denemelerde sabit kalır. */
    val reconnectDelaysMs: List<Long> = listOf(500, 1_000, 2_000),
    /** Bu uzunluğu aşan bildirim bozuktur. */
    val maxLineLength: Int = 128,
    val batteryPctRange: IntRange = 0..100,
    val maxAbsTiltDeg: Float = 90f,
    /** Gönderim aralığı (1 Hz). */
    val nominalIntervalMs: Long = 1_000,
) {
    /** [GattLink] ve [BleScanner]'ın robotun UUID'leriyle çalışması için. */
    fun gattConfig() = ProtocolConfig(bleServiceUuid = serviceUuid, bleTelemetryUuid = telemetryUuid)

    fun isRobot(device: ScannedRobot): Boolean =
        device.hasTelemetryService || device.name?.startsWith(namePrefix, ignoreCase = true) == true
}
