package com.cdtp_project.first.ui

import java.util.Locale

/** Sayaç biçimi: `dd:ss.s` (dakika:saniye.onda biri). */
fun formatElapsed(ms: Long): String {
    val t = ms.coerceAtLeast(0)
    val minutes = t / 60_000
    val seconds = (t % 60_000) / 1000
    val tenths = (t % 1000) / 100
    return String.format(Locale.ROOT, "%02d:%02d.%d", minutes, seconds, tenths)
}
