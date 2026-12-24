package com.cdtp_project.first.telemetry

import android.content.Context
import androidx.core.content.edit

/** Son kullanılan robot. Eldiveninki [PrefsLastRobotStore]'da, ayrı dosyada durur. */
class PrefsRobotDeviceStore(context: Context) : LastRobotStore {
    private val prefs = context.getSharedPreferences("robot_ble_device", Context.MODE_PRIVATE)

    override fun load(): ScannedRobot? =
        prefs.getString("address", null)?.let { ScannedRobot(prefs.getString("name", null), it) }

    override fun save(robot: ScannedRobot) = prefs.edit {
        putString("address", robot.address)
        putString("name", robot.name)
    }
}
