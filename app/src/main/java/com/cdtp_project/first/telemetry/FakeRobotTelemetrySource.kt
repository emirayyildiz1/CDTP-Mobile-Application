package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.Random

enum class RobotFakeScenario {
    /** Sabit pil, ±1° gürültülü eğim. */
    NORMAL,

    /** NORMAL ile aynı; ara sıra 3 s sessizlik. */
    GAP,
}

/** Robot olmadan arayüzü denemek için: saniyede bir satır METNİ üretir, gerçek parser'dan geçirir. */
class FakeRobotTelemetrySource(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val scenario: RobotFakeScenario,
    private val config: RobotBleConfig = AppConfig.robotBle,
    private val parser: RobotTelemetryParser = RobotTelemetryParser(config),
) : RobotTelemetrySource {

    private val _telemetry = MutableSharedFlow<RobotTelemetry>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val _link = MutableStateFlow<LinkState>(LinkState.Disconnected)
    private val _malformedCount = MutableStateFlow(0)
    private var job: Job? = null

    override val telemetry = _telemetry.asSharedFlow()
    override val link = _link.asStateFlow()
    override val malformedCount = _malformedCount.asStateFlow()

    override suspend fun connect(address: String) {
        disconnect()
        _malformedCount.value = 0
        _link.value = LinkState.Connected
        job = scope.launch {
            val random = Random(1)
            var tick = 0
            while (isActive) {
                lineAt(tick++, random)?.let { line ->
                    val parsed = parser.parse(line, clock())
                    if (parsed == null) _malformedCount.update { it + 1 } else _telemetry.tryEmit(parsed)
                }
                delay(config.nominalIntervalMs)
            }
        }
    }

    override suspend fun disconnect() {
        job?.cancelAndJoin()
        job = null
        _link.value = LinkState.Disconnected
    }

    /** `null` = o saniyede robot sessiz. Art arda iki sessiz saniye 3 s'lik boşluk yapar. */
    private fun lineAt(tick: Int, random: Random): String? {
        if (scenario == RobotFakeScenario.GAP && tick % GAP_EVERY >= GAP_EVERY - 2) return null
        val tilt = random.nextDouble() * 2 - 1
        return String.format(Locale.ROOT, "%d,%d,%d,%.2f", tick, tick * 1_000L, 78, tilt)
    }

    private companion object {
        const val GAP_EVERY = 15
    }
}
