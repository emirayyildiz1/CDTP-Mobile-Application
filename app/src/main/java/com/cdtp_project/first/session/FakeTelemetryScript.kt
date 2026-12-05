package com.cdtp_project.first.session

import com.cdtp_project.first.telemetry.ConnectionState
import com.cdtp_project.first.telemetry.ParseResult
import com.cdtp_project.first.telemetry.ReceivedLine
import com.cdtp_project.first.telemetry.TelemetryParser
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.telemetry.TelemetrySource
import com.cdtp_project.first.vision.FakeScenario
import com.cdtp_project.first.vision.FakeVisionSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.Random
import kotlin.math.exp

/**
 * Sahte test senaryosunun robot satırları: görüntü senaryosuyla ([FakeVisionSource]) aynı zaman
 * çizgisinde, robotun göndereceği satır METNİ (`seq,t_ms,battery_pct,tilt_deg,battery_mv`).
 * Saf fonksiyon: aynı senaryo ve saniye için hep aynı satır. `null` = o saniyede satır gelmez.
 *
 * Arkadaşın `telemetry.FakeTelemetrySource`'u bağlantı senaryolarını (kopma, bozuk satır,
 * yeniden başlama) tek başına üretir; bu betik ise her görevin geçen/kalan durumunu görüntüyle
 * eşzamanlı üretir (ör. yerleşmeden 1 s sonra şarj başlar).
 */
object FakeTelemetryScript {

    /** Test başından [tick]. saniyedeki satır. */
    fun lineAt(s: FakeScenario, tick: Int): String? {
        // Ardışık tohumlar java.util.Random'da benzer ilk değer verir; tohum karıştırılır.
        val rnd = Random((tick + 1) * -0x61c8864680b583ebL xor SEED)
        val seq = tick.toLong()
        var pct = 78
        var mv = 11_870
        var tilt = noise(rnd, 0.5)

        when (s) {
            FakeScenario.RECOVERY -> if (tick >= RECOVERY_AT) {
                // İtilme: 10°, sonra sönümlü salınım (10, −5,1, 2,6, −1,3, 0,7 …).
                val p = tick - RECOVERY_AT
                tilt = 10.0 * exp(-p / 1.5) * (if (p % 2 == 0) 1 else -1) + noise(rnd, 0.05)
            }
            FakeScenario.TIP_OVER -> if (tick >= TIP_AT) tilt = minOf(45.0, 15.0 * (tick - TIP_AT + 1))
            FakeScenario.LINK_GAP -> {
                if (tick in GAP_TICKS) return null
                if (tick == MALFORMED_TICK) return "$tick,${tick * 1000},78"
            }
            FakeScenario.DOCK, FakeScenario.DOCK_NO_CHARGE, FakeScenario.INTEGRATED -> {
                pct = 62; mv = 11_600
                val dockAt = if (s == FakeScenario.INTEGRATED) FakeVisionSource.INTEGRATED_DOCK_AT_S else FakeVisionSource.DOCK_AT_S
                // İstasyona yaslanınca eğim sabitlenir (yaklaşık +3°).
                if (tick >= dockAt) tilt = 3.0 + noise(rnd, 0.3)
                val chargeFrom = dockAt.toInt() + 1
                if (s != FakeScenario.DOCK_NO_CHARGE && tick >= chargeFrom) {
                    val k = tick - chargeFrom
                    mv += 40 * k
                    pct += k / 15
                }
            }
            else -> Unit
        }
        val tMs = 120_000L + seq * 1_000 + rnd.nextInt(10)
        return String.format(Locale.ROOT, "%d,%d,%d,%.2f,%d", 500 + seq, tMs, pct, tilt, mv)
    }

    private fun noise(rnd: Random, amplitude: Double) = (rnd.nextDouble() * 2 - 1) * amplitude

    private const val SEED = 7L
    private const val RECOVERY_AT = 5
    private const val TIP_AT = 8
    private val GAP_TICKS = 3..5
    private const val MALFORMED_TICK = 7
}

/**
 * [FakeTelemetryScript] satırlarını 1 Hz üreten, GERÇEK ayrıştırıcıdan geçiren telemetri kaynağı.
 * `start()` anı test başlangıcıdır (ilk satır hemen gelir). Bluetooth kaynağıyla aynı arayüz.
 */
class ScriptedTelemetrySource(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val scenario: FakeScenario,
    private val parser: TelemetryParser = TelemetryParser(),
    private val intervalMs: Long = 1_000,
) : TelemetrySource {
    private val _lines = MutableSharedFlow<ReceivedLine>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    private var job: Job? = null

    override val lines: Flow<ReceivedLine> = _lines.asSharedFlow()
    override val samples: Flow<TelemetrySample> = lines.mapNotNull { (it.result as? ParseResult.Ok)?.sample }
    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    override suspend fun start() {
        if (job?.isActive == true) return
        _connection.value = ConnectionState.Connected
        val t0 = clock()
        job = scope.launch {
            var tick = 0
            while (isActive) {
                // Sapma birikmesin: her satır t0 + tick·aralık anında.
                val wait = t0 + tick * intervalMs - clock()
                if (wait > 0) delay(wait)
                FakeTelemetryScript.lineAt(scenario, tick)?.let { text ->
                    val now = clock()
                    _lines.emit(ReceivedLine(text, now, parser.parse(text, now)))
                }
                tick++
            }
        }
    }

    override suspend fun stop() {
        job?.cancel()
        job = null
        _connection.value = ConnectionState.Disconnected
    }
}
