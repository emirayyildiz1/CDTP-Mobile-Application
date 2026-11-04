package com.cdtp_project.first.telemetry

/** Bağlantı kalitesi istatistikleri. */
data class ConnectionStats(
    val samplesReceived: Long = 0,
    /** seq boşluklarından hesaplanan kayıp satır sayısı. */
    val lostLines: Long = 0,
    /** Eşiği (2 s) aşan boşluk sayısı. */
    val dropoutCount: Int = 0,
    /** Ardışık iki örnek arasındaki en uzun boşluk (süren boşluk dahil), ms. */
    val longestGapMs: Long = 0,
    /** Şu an eşiği aşan bir boşluğun içinde miyiz. */
    val isDroppedOut: Boolean = false,
)

/**
 * Örneklerin geliş zamanlarından kopma ve kayıp satır istatistiği çıkaran saf sınıf.
 * Zaman dışarıdan (monotonik saat, ms) verilir; böylece birim testte doğrudan sınanır.
 *
 * - İki örnek arası boşluk [gapThresholdMs]'den **büyükse** kopma sayılır (eşit değil).
 * - Kopma süre giderken [check] ile tespit edilir; aynı boşluk bir kez sayılır.
 * - seq bir öncekinden büyük ve ardışık değilse aradakiler kayıp sayılır;
 *   seq geriye giderse/tekrarlanırsa (robot yeniden başladı) kayıp sayılmaz.
 */
class ConnectionMonitor(private val gapThresholdMs: Long = DEFAULT_GAP_THRESHOLD_MS) {

    private var lastSeq: Long? = null
    private var lastArrivalMs: Long? = null
    private var currentGapCounted = false

    var stats = ConnectionStats()
        @Synchronized get
        private set

    @Synchronized
    fun onSample(seq: Long, nowMs: Long) {
        val prevSeq = lastSeq
        val lost = if (prevSeq != null && seq > prevSeq + 1) seq - prevSeq - 1 else 0

        var s = stats.copy(samplesReceived = stats.samplesReceived + 1, lostLines = stats.lostLines + lost)
        lastArrivalMs?.let { prev -> s = applyGap(s, nowMs - prev) }

        stats = s.copy(isDroppedOut = false)
        lastSeq = seq
        lastArrivalMs = nowMs
        currentGapCounted = false
    }

    /** Yeni örnek gelmeden, süren boşluğu değerlendirir (watchdog). */
    @Synchronized
    fun check(nowMs: Long) {
        val prev = lastArrivalMs ?: return
        val s = applyGap(stats, nowMs - prev)
        stats = s.copy(isDroppedOut = s.isDroppedOut || (nowMs - prev) > gapThresholdMs)
    }

    @Synchronized
    fun reset() {
        lastSeq = null
        lastArrivalMs = null
        currentGapCounted = false
        stats = ConnectionStats()
    }

    private fun applyGap(s: ConnectionStats, gapMs: Long): ConnectionStats {
        var r = s.copy(longestGapMs = maxOf(s.longestGapMs, gapMs))
        if (gapMs > gapThresholdMs && !currentGapCounted) {
            currentGapCounted = true
            r = r.copy(dropoutCount = r.dropoutCount + 1)
        }
        return r
    }

    companion object {
        const val DEFAULT_GAP_THRESHOLD_MS = 2000L
    }
}
