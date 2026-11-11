package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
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

/** Sahte kaynak senaryoları (prompt.txt bölüm 5.3). `tools/fake_robot.py` aynılarını üretir. */
enum class FakeScenario {
    /** Sabit pil, küçük gürültülü eğim (±1°). */
    NORMAL,

    /** Ara sıra 3 s sessizlik; o sırada gönderilen satırlar kaybolur (kopma testi). */
    GAP_3S,

    /** Ara sıra seq atlar; satır zamanlaması düzenli kalır. */
    SKIP_SEQ,

    /** Ara sıra bozuk satır. */
    MALFORMED,

    /** Eğim 10°'den 0°'a sönümlü salınımla döner; 30 s'de bir tekrarlar. */
    RECOVERY,

    /** Belirli bir andan sonra pil gerilimi ve yüzdesi artmaya başlar. */
    CHARGING,

    /** seq ve t_ms bir kez sıfırlanır (robot yeniden başladı). */
    ROBOT_RESTART,
}

/**
 * Senaryonun satır METNİNİ üreten saf üreteç. Aynı tohum ve tik için hep aynı satırı verir.
 * `null` = o tikte robot sessiz (satır gelmez).
 */
class FakeLineGenerator(private val scenario: FakeScenario, private val seed: Long = 1) {

    fun lineAt(tick: Int): String? {
        val rnd = Random(seed * 1_000_003L + tick)
        var seq = tick.toLong()
        var pct = 78
        var mv = 11_870
        var tilt = noise(rnd, 1.0)

        when (scenario) {
            FakeScenario.NORMAL -> Unit
            FakeScenario.GAP_3S -> if (tick % GAP_EVERY >= GAP_EVERY - 2) return null
            FakeScenario.SKIP_SEQ -> seq = tick + SKIP_SIZE * (tick / SKIP_EVERY).toLong()
            FakeScenario.MALFORMED -> if (tick % MALFORMED_EVERY == 3) {
                return BAD_LINES[(tick / MALFORMED_EVERY) % BAD_LINES.size]
            }
            FakeScenario.RECOVERY -> {
                val p = tick % RECOVERY_PERIOD
                tilt = if (p < RECOVERY_DAMPED) {
                    // 1 Hz'de örneklenmiş sönümlü salınım: 10, -6,7, 4,5, -3,0, 2,0, -1,3 ...
                    10.0 * exp(-p / 2.5) * (if (p % 2 == 0) 1 else -1) + noise(rnd, 0.1)
                } else {
                    noise(rnd, 0.2)
                }
            }
            FakeScenario.CHARGING -> {
                tilt = noise(rnd, 0.3)
                val charging = (tick - CHARGE_FROM).coerceAtLeast(0)
                mv = 11_600 + 25 * charging
                pct = 62 + charging / 10
            }
            FakeScenario.ROBOT_RESTART -> if (tick < RESTART_AT) {
                seq = 300L + tick
            } else {
                seq = (tick - RESTART_AT).toLong()
            }
        }
        val tMs = seq * 1_000 + rnd.nextInt(10)
        return String.format(Locale.ROOT, "%d,%d,%d,%.2f,%d", seq, tMs, pct, tilt, mv)
    }

    private fun noise(rnd: Random, amplitude: Double) = (rnd.nextDouble() * 2 - 1) * amplitude

    private companion object {
        const val GAP_EVERY = 15
        const val SKIP_EVERY = 10
        const val SKIP_SIZE = 2
        const val MALFORMED_EVERY = 7
        const val RECOVERY_PERIOD = 30
        const val RECOVERY_DAMPED = 20
        const val CHARGE_FROM = 10
        const val RESTART_AT = 20

        /** Bölüm 11'deki bozuk satır türleri. */
        val BAD_LINES = listOf(
            "152,152034,78",
            "15a,152034,78,-1.25",
            "153,153035,78,-0,98,11870",
            "154,154036,140,0.50",
            "155,155037,78,95.00",
            "",
            "1,1000,50," + "9".repeat(130),
        )
    }
}

/**
 * Sahte telemetri kaynağı: senaryonun satır metnini 1 Hz üretir ve GERÇEK parser'dan geçirir.
 * Zaman [clock] ile enjekte edilir; testte sanal zaman kullanılır.
 */
class FakeTelemetrySource(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    scenario: FakeScenario,
    seed: Long = 1,
    private val parser: TelemetryParser = TelemetryParser(),
    private val intervalMs: Long = AppConfig.protocol.nominalIntervalMs,
) : TelemetrySource {

    private val generator = FakeLineGenerator(scenario, seed)
    private val _lines = MutableSharedFlow<ReceivedLine>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    private var job: Job? = null

    override val lines: Flow<ReceivedLine> = _lines.asSharedFlow()
    override val samples: Flow<TelemetrySample> =
        lines.mapNotNull { (it.result as? ParseResult.Ok)?.sample }
    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    override suspend fun start() {
        if (job?.isActive == true) return
        _connection.value = ConnectionState.Connecting
        _connection.value = ConnectionState.Connected
        job = scope.launch {
            var tick = 0
            while (isActive) {
                generator.lineAt(tick)?.let { text ->
                    val now = clock()
                    _lines.emit(ReceivedLine(text, now, parser.parse(text, now)))
                }
                tick++
                delay(intervalMs)
            }
        }
    }

    override suspend fun stop() {
        job?.cancel()
        job = null
        _connection.value = ConnectionState.Disconnected
    }
}
