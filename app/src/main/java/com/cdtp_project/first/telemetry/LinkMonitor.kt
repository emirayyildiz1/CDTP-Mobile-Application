package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.ui.model.LinkStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/**
 * Tek bir cihazın veri akışını izler; her cihazın kendi nesnesi vardır. [gapThresholdMs]'yi aşan
 * boşluk kopmadır ve sürerken de sayılır. `seq` geriye giderse cihaz yeniden başlamıştır,
 * kayıp sayılmaz.
 */
class LinkMonitor(private val gapThresholdMs: Long = AppConfig.protocol.linkGapThresholdMs) {
    private var firstAt: Long? = null
    private var lastAt: Long? = null
    private var lastSeq = 0L
    private var received = 0
    private var gaps = 0
    private var longestGap = 0L
    private var lost = 0L
    private var malformed = 0

    @Synchronized
    fun reset() {
        firstAt = null
        lastAt = null
        received = 0
        gaps = 0
        longestGap = 0
        lost = 0
        malformed = 0
    }

    @Synchronized
    fun onValid(seq: Long, atMs: Long) {
        val previous = lastAt
        if (previous == null) {
            firstAt = atMs
        } else {
            val interval = atMs - previous
            if (interval > gapThresholdMs) {
                gaps++
                longestGap = maxOf(longestGap, interval)
            }
            if (seq > lastSeq) lost += seq - lastSeq - 1
        }
        lastAt = atMs
        lastSeq = seq
        received++
    }

    @Synchronized
    fun onMalformed() {
        malformed++
    }

    /** Son geçerli verinin yaşı; henüz veri gelmediyse `null`. */
    @Synchronized
    fun lastDataAgeMs(nowMs: Long): Long? = lastAt?.let { (nowMs - it).coerceAtLeast(0) }

    @Synchronized
    fun stats(nowMs: Long): LinkStats {
        val openGap = lastDataAgeMs(nowMs)?.takeIf { it > gapThresholdMs }
        return LinkStats(
            gapCount = gaps + if (openGap != null) 1 else 0,
            longestGapMs = maxOf(longestGap, openGap ?: 0),
            lostLines = lost.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            malformedLines = malformed,
            meanIntervalMs = if (received > 1) (lastAt!! - firstAt!!) / (received - 1) else null,
        )
    }
}

/**
 * Eldiven uyarlayıcısı: eldiven kaynağını değiştirmeden, içinden geçen satırları [monitor]'a
 * bildirir. [lines] tek abone (ConnectionController) içindir.
 */
class MonitoredTelemetrySource(
    private val delegate: TelemetrySource,
    private val monitor: LinkMonitor,
) : TelemetrySource by delegate {

    override val lines: Flow<ReceivedLine> = delegate.lines.onEach { line ->
        when (val result = line.result) {
            is ParseResult.Ok -> monitor.onValid(result.sample.seq, line.atElapsedMs)
            is ParseResult.Malformed -> monitor.onMalformed()
        }
    }

    override suspend fun start() {
        monitor.reset()
        delegate.start()
    }
}
