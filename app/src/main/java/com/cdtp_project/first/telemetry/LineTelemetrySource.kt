package com.cdtp_project.first.telemetry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update

/**
 * Ham metin satırı üreten kaynakların ortak tabanı: satırları [TelemetryParser] ile
 * ayrıştırır, bozuk satırları sayar ve bağlantı durumunu tutar.
 * Alt sınıflar yalnızca [rawLines] akışını sağlar.
 */
abstract class LineTelemetrySource : TelemetrySource {

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _parseErrorCount = MutableStateFlow(0L)
    override val parseErrorCount: StateFlow<Long> = _parseErrorCount.asStateFlow()

    /** `\n` ile ayrılmış satırlar (satır sonu karakteri olmadan da olabilir). */
    protected abstract fun rawLines(): Flow<String>

    protected fun setConnectionState(state: ConnectionState) {
        _connectionState.value = state
    }

    override val samples: Flow<TelemetrySample> = flow {
        rawLines().collect { line ->
            when (val result = TelemetryParser.parse(line)) {
                is ParseResult.Success -> emit(result.sample)
                is ParseResult.Failure -> _parseErrorCount.update { it + 1 }
            }
        }
    }.onCompletion { setConnectionState(ConnectionState.Disconnected) }
}
