package com.cdtp_project.first.ui.model

import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.telemetry.RobotCommand
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState

/*
 * Ekranların gösterdiği durum. Ekranlar yalnız bu sınıfları okur; veriyi kimin ürettiğini
 * bilmez. Sonraki adımlarda TelemetrySource + LinkMonitor (adım 3–4), VisionSource (5),
 * TestSession (6), Evaluator (7) ve kayıt (8) bu durumları üretecek.
 */

/** Bağlantı durum şeridinin içeriği. */
sealed interface LinkStatus {
    data object Disconnected : LinkStatus
    data object Connecting : LinkStatus

    /** @property lastDataAgeMs son satırdan beri geçen süre; henüz satır gelmediyse `null`. */
    data class Connected(val deviceName: String, val lastDataAgeMs: Long?) : LinkStatus

    data class Reconnecting(val attempt: Int) : LinkStatus

    /** Soket açık olsa bile eşikten uzun süredir veri gelmiyorsa kopmadır (bölüm 5.3). */
    fun isGap(gapThresholdMs: Long): Boolean =
        this is Connected && lastDataAgeMs != null && lastDataAgeMs > gapThresholdMs

    fun level(gapThresholdMs: Long): StatusLevel = when (this) {
        Disconnected, Connecting -> StatusLevel.NEUTRAL
        is Reconnecting -> StatusLevel.WARNING
        is Connected -> when {
            lastDataAgeMs == null -> StatusLevel.WARNING
            isGap(gapThresholdMs) -> StatusLevel.ERROR
            else -> StatusLevel.OK
        }
    }
}

/** Bağlantı istatistikleri (LinkMonitor, adım 4). */
data class LinkStats(
    val gapCount: Int = 0,
    val longestGapMs: Long = 0,
    val lostLines: Int = 0,
    val malformedLines: Int = 0,
    val meanIntervalMs: Long? = null,
)

/**
 * Ana ekrandaki telemetri paneli: robottan gelen son satırın alanları ve bağlantı kalitesi.
 * Akış yoksa tüm alanlar `null`'dır ve "--" gösterilir; hiçbir değer uydurulmaz.
 */
data class TelemetryReadout(
    val tiltDeg: Float? = null,
    val batteryPct: Int? = null,
    val batteryMv: Int? = null,
    val command: RobotCommand? = null,
    val seq: Long? = null,
    val robotTimeMs: Long? = null,
    val lastDataAgeMs: Long? = null,
    /** Akış/oturum yoksa `null`; sayaçlar da "--" gösterilir. */
    val stats: LinkStats? = null,
) {
    companion object {
        fun from(sample: TelemetrySample?, nowElapsedMs: Long, stats: LinkStats?) = TelemetryReadout(
            tiltDeg = sample?.tiltDeg,
            batteryPct = sample?.batteryPct,
            batteryMv = sample?.batteryMv,
            command = sample?.command,
            seq = sample?.seq,
            robotTimeMs = sample?.robotTimeMs,
            lastDataAgeMs = sample?.let { (nowElapsedMs - it.receivedAtElapsedMs).coerceAtLeast(0) },
            stats = stats,
        )
    }
}

/**
 * Eğimin gösterim bandı. Eşikler EvaluationConfig'ten: |eğim| ≥ toparlanma tetik eşiği (8°)
 * uyarı, devrilme eşiğini (30°) aşarsa hata. Toparlanmanın kendisi (10 s içinde dönüş) adım 4'te.
 */
enum class TiltBand { NORMAL, ABOVE_RECOVERY, TIPPED }

fun tiltBand(tiltDeg: Float?, c: EvaluationConfig): TiltBand {
    if (tiltDeg == null) return TiltBand.NORMAL
    val a = kotlin.math.abs(tiltDeg)
    return when {
        a > c.tipOverDeg -> TiltBand.TIPPED
        a >= c.recoveryTriggerDeg -> TiltBand.ABOVE_RECOVERY
        else -> TiltBand.NORMAL
    }
}

/** Canlı izleme ekranı. Bilinmeyen değer `null`'dır ve "—" gösterilir. */
data class LiveUiState(
    val task: TaskType?,
    val link: LinkStatus = LinkStatus.Disconnected,
    val elapsedMs: Long = 0,
    val batteryPct: Int? = null,
    val batteryMv: Int? = null,
    val tiltDeg: Float? = null,
    /** Telemetriden çıkarılan toparlanma durumu (bölüm 7). */
    val recovering: Boolean = false,
    /** Görüntü verisi yoksa `false`; hareket ve yön alanında "Kamera bağlı değil" yazar. */
    val cameraConnected: Boolean = false,
    val motion: MotionState? = null,
    val direction: Direction? = null,
    /** LinkMonitor (adım 4) bağlanana kadar `null`; ölçülmemiş sayaç gösterilmez. */
    val stats: LinkStats? = null,
)

enum class Verdict { PASSED, FAILED }

/** Ölçüt durumu. Görüntü verisi eksikse NOT_MEASURED; karar KALDI olur (bölüm 7). */
enum class CriterionStatus { MET, NOT_MET, NOT_MEASURED }

/** Ölçüt tablosunun bir satırı: ölçüt · ölçülen · eşik · durum. Metinler gösterime hazırdır. */
data class CriterionRow(
    val name: String,
    val measured: String,
    val threshold: String,
    val status: CriterionStatus,
)

/** Sonuç ekranı. */
data class ResultUiState(
    val task: TaskType,
    val verdict: Verdict,
    val durationMs: Long,
    val criteria: List<CriterionRow>,
    val stats: LinkStats,
    val batteryStartPct: Int?,
    val batteryEndPct: Int?,
    val maxAbsTiltDeg: Float?,
)

/** Taramada bulunan veya son kullanılan cihaz. Adını yayınlamayan cihazda [name] `null`'dır. */
data class RobotDevice(
    val name: String?,
    val address: String,
    val lastUsed: Boolean,
    /** Telemetri servisini yayınlıyor. */
    val isRobot: Boolean = false,
) {
    val label: String get() = name ?: address
}

enum class ScanState { NOT_STARTED, SCANNING, FINISHED }

/** Kullanıcının çözmesi gereken bağlantı sorunu. */
enum class ConnectionProblem { PERMISSION_DENIED, BLUETOOTH_OFF, LOCATION_OFF, SCAN_FAILED }

enum class SourceKind { ROBOT_BLUETOOTH, FAKE }

data class ConnectionUiState(
    val link: LinkStatus = LinkStatus.Disconnected,
    val source: SourceKind = SourceKind.ROBOT_BLUETOOTH,
    val devices: List<RobotDevice> = emptyList(),
    val scan: ScanState = ScanState.NOT_STARTED,
    val selectedAddress: String? = null,
    val problem: ConnectionProblem? = null,
    val telemetry: TelemetryReadout = TelemetryReadout(),
    /** Son gelen satır çözümlenemediyse satırın kendisi; geçerli satır gelince `null`. */
    val malformedLine: String? = null,
)

enum class Integrity { VERIFIED, BROKEN }

/** Geçmiş listesinin bir satırı (adım 8: Room + HashChain). */
data class HistoryRow(
    val sessionId: String,
    val dateText: String,
    val task: TaskType,
    val verdict: Verdict,
    val integrity: Integrity,
)

/**
 * Yapılandırma nesnesinin alanlarını (ad, değer) olarak verir; Geliştirici ekranı bunu salt okunur
 * listeler. Yansıma kullanılır ki yeni bir eşik eklenince ekran ayrıca güncellenmeden göstersin.
 */
fun configRows(config: Any): List<Pair<String, String>> =
    config.javaClass.declaredFields
        .filterNot { it.isSynthetic || java.lang.reflect.Modifier.isStatic(it.modifiers) }
        .map { field ->
            field.isAccessible = true
            field.name to field.get(config).toString()
        }
