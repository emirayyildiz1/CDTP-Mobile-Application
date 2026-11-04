package com.cdtp_project.first.telemetry

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Locale
import kotlin.math.sin

/**
 * Uygulama içinde robot yerine protokol satırı üreten sahte kaynak.
 * Satırlar gerçek kaynaktaki gibi metin olarak üretilip ayrıştırıcıdan geçer.
 *
 * @param periodMs satırlar arası süre (varsayılan 1 Hz)
 * @param pauseAfterSeq bu seq gönderildikten sonra eklenecek ek bekleme (ms) – kopma testi için
 * @param skippedSeqs gönderilmeyecek seq'ler – kayıp satır testi için
 * @param corruptSeqs bozuk gönderilecek seq'ler – hata sayacı testi için
 * @param maxLines bu kadar satır gönderilince akış biter; null ise sonsuz
 */
class FakeTelemetrySource(
    private val periodMs: Long = 1000L,
    private val pauseAfterSeq: Map<Long, Long> = emptyMap(),
    private val skippedSeqs: Set<Long> = emptySet(),
    private val corruptSeqs: Set<Long> = emptySet(),
    private val maxLines: Int? = null,
) : LineTelemetrySource() {

    override fun rawLines(): Flow<String> = flow {
        setConnectionState(ConnectionState.Connected)
        var seq = 1L
        var robotTimeMs = 0L
        var sent = 0
        while (maxLines == null || sent < maxLines) {
            if (seq !in skippedSeqs) {
                emit(if (seq in corruptSeqs) corruptLine(seq, robotTimeMs) else line(seq, robotTimeMs))
                sent++
                if (maxLines != null && sent >= maxLines) break
            }
            val wait = periodMs + (pauseAfterSeq[seq] ?: 0L)
            delay(wait)
            robotTimeMs += wait
            seq++
        }
    }

    private fun line(seq: Long, robotTimeMs: Long): String {
        // Pil her 60 satırda %1 düşer; eğim küçük bir salınım yapar.
        val battery = (100 - ((seq - 1) / 60).toInt()).coerceAtLeast(0)
        val tilt = 2.0 * sin(seq * 0.5)
        // Locale.US: Türkçe yerel ayarda virgüllü ondalık üretilmesin.
        return String.format(Locale.US, "%d,%d,%d,%.2f", seq, robotTimeMs, battery, tilt)
    }

    private fun corruptLine(seq: Long, robotTimeMs: Long) = "$seq,$robotTimeMs,??,bozuk"
}
