package com.cdtp_project.first.telemetry

import android.os.SystemClock

/** Monotonik saat (ms). Testlerde sanal zamanla değiştirilir. */
fun interface MonotonicClock {
    fun nowMs(): Long
}

/** Uygulamada kullanılan saat: cihaz uykudayken de ilerler, saat ayarından etkilenmez. */
object SystemMonotonicClock : MonotonicClock {
    override fun nowMs(): Long = SystemClock.elapsedRealtime()
}
