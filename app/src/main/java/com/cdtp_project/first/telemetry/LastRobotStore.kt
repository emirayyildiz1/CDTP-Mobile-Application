package com.cdtp_project.first.telemetry

import android.content.Context
import androidx.core.content.edit

/** Son bağlanılan robotu hatırlar (prompt.txt bölüm 6). */
interface LastRobotStore {
    fun load(): ScannedRobot?
    fun save(robot: ScannedRobot)
}

class PrefsLastRobotStore(context: Context) : LastRobotStore {
    private val prefs = context.getSharedPreferences("last_robot", Context.MODE_PRIVATE)

    override fun load(): ScannedRobot? =
        prefs.getString("address", null)?.let { ScannedRobot(prefs.getString("name", null), it) }

    override fun save(robot: ScannedRobot) = prefs.edit {
        putString("address", robot.address)
        putString("name", robot.name)
    }
}
