package com.cdtp_project.first.telemetry

import com.cdtp_project.first.AppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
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
import java.io.IOException

/** Robota tek bir BLE bağlantısı. Gerçeği [GattLink]; testte sahtesi kullanılır. */
fun interface BleLink {
    /**
     * Bağlanır, telemetriye abone olunca [onReady]'yi çağırır ve gelen baytları [onBytes]'a verir.
     * Normal dönmez: bağlantı kurulamaz veya koparsa [IOException] fırlatır.
     */
    suspend fun stream(onReady: () -> Unit, onBytes: (ByteArray) -> Unit)
}

/**
 * BLE telemetri kaynağı (prompt.txt bölüm 6). [stop] çağrılana kadar bağlantıyı ayakta tutar;
 * koparsa [ProtocolConfig.reconnectDelaysMs] aralıklarıyla yeniden dener.
 */
class BleTelemetrySource(
    private val link: BleLink,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val config: ProtocolConfig = AppConfig.protocol,
    private val parser: TelemetryParser = TelemetryParser(config),
) : TelemetrySource {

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
        job = scope.launch {
            var failures = 0
            while (isActive) {
                val receiver = LineReceiver()
                try {
                    link.stream(
                        onReady = {
                            failures = 0
                            _connection.value = ConnectionState.Connected
                        },
                        onBytes = receiver::onBytes,
                    )
                } catch (_: IOException) {
                    // Bağlantı yok veya koptu: aşağıda yeniden denenir.
                }
                val wait = config.reconnectDelaysMs[failures.coerceAtMost(config.reconnectDelaysMs.lastIndex)]
                failures++
                _connection.value = ConnectionState.Reconnecting(failures)
                delay(wait)
            }
        }
    }

    override suspend fun stop() {
        job?.cancelAndJoin()
        job = null
        _connection.value = ConnectionState.Disconnected
    }

    /** Tek bağlantının bayt akışını satırlara çevirir. */
    private inner class LineReceiver {
        private val assembler = LineAssembler(config.maxLineLength)
        private var synced = false

        fun onBytes(bytes: ByteArray) {
            var data = bytes
            if (!synced) {
                // Abonelik bir satırın ortasına denk gelebilir. Yarım satır geçerli gibi
                // çözümlenebileceği için ("52,1000,78,0.5") ilk '\n'e kadar olan kısım atılır.
                val newline = bytes.indexOf('\n'.code.toByte())
                if (newline < 0) return
                synced = true
                data = bytes.copyOfRange(newline + 1, bytes.size)
            }
            val now = clock()
            assembler.feed(data).forEach { chunk ->
                val text = when (chunk) {
                    is LineAssembler.Chunk.Line -> chunk.text
                    is LineAssembler.Chunk.Overflow -> chunk.head
                }
                _lines.tryEmit(ReceivedLine(text, now, parser.parse(text, now)))
            }
        }
    }
}
