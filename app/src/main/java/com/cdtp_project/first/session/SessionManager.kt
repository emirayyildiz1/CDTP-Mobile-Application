package com.cdtp_project.first.session

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.FileProvider
import com.cdtp_project.first.evaluation.Evaluation
import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.record.EventType
import com.cdtp_project.first.record.HashChain
import com.cdtp_project.first.record.RecordStore
import com.cdtp_project.first.record.SessionLog
import com.cdtp_project.first.record.StoredSession
import com.cdtp_project.first.report.ReportBuilder
import com.cdtp_project.first.report.ReportCriterion
import com.cdtp_project.first.report.ReportData
import com.cdtp_project.first.telemetry.TelemetrySample
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.telemetry.ParseResult
import com.cdtp_project.first.telemetry.ReceivedLine
import kotlinx.coroutines.CoroutineStart
import com.cdtp_project.first.telemetry.TelemetrySource
import com.cdtp_project.first.ui.model.CriterionRow
import com.cdtp_project.first.ui.model.CriterionStatus
import com.cdtp_project.first.ui.model.HistoryRow
import com.cdtp_project.first.ui.model.Integrity
import com.cdtp_project.first.ui.model.LinkStats
import com.cdtp_project.first.ui.model.ResultUiState
import com.cdtp_project.first.ui.model.Verdict
import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState
import com.cdtp_project.first.vision.FakeScenario
import com.cdtp_project.first.vision.FakeVisionSource
import com.cdtp_project.first.vision.VisionSample
import com.cdtp_project.first.vision.camera.VisionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/** Canlı izleme ekranının oturum tarafı. */
data class LiveState(
    val phase: SessionPhase = SessionPhase.IDLE,
    val task: TaskType? = null,
    val elapsedMs: Long = 0,
    val vision: VisionSample? = null,
    val tiltDeg: Float? = null,
    val batteryPct: Int? = null,
    val batteryMv: Int? = null,
    val recovering: Boolean = false,
)

/** Gösterilen sonuç ve ait olduğu kayıt. */
data class ResultView(val sessionId: String, val ui: ResultUiState, val reportFile: File?)

/**
 * Test oturumlarını yönetir (prompt.txt adım 6–9): görev akışı, görüntü ve telemetri verisinin
 * toplanması, otomatik bitiş, değerlendirme, değiştirilemez kayıt ve PDF rapor.
 * Bütün durum değişiklikleri tek bir iş parçacığında yapılır.
 */
class SessionManager(
    private val context: Context,
    private val vision: VisionController,
    private val cfg: EvaluationConfig,
) {
    private val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "session") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val root = File(context.filesDir, "records")
    private val session = TestSession(cfg)
    private var log: SessionLog? = null
    private var sessionId: String? = null
    private var lastVisionLogMs = 0L
    private var lastLogged: VisionSample? = null
    private var telemetryJob: Job? = null
    private var fakeTelemetry: ScriptedTelemetrySource? = null
    private var fakeTelemetryJob: Job? = null

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()
    private val _result = MutableStateFlow<ResultView?>(null)
    val result: StateFlow<ResultView?> = _result.asStateFlow()
    /** Seçiliyse test kameradan değil sahte görüntü senaryosundan beslenir (geliştirici aracı). */
    private val _fake = MutableStateFlow<FakeScenario?>(null)
    val fakeScenario: StateFlow<FakeScenario?> = _fake.asStateFlow()
    fun setFakeScenario(s: FakeScenario?) { _fake.value = s }

    private val _history = MutableStateFlow<List<HistoryRow>>(emptyList())
    val history: StateFlow<List<HistoryRow>> = _history.asStateFlow()

    init {
        scope.launch { vision.samples.collect { if (_fake.value == null) onVision(it) } }
        scope.launch {
            while (true) {
                delay(100)
                tick()
            }
        }
    }

    /**
     * Telemetri kaynağını bağlar (mobil uygulama tarafı: Bluetooth / sahte kaynak). Bağlanana
     * kadar telemetriye bağlı ölçütler (eğim, şarj) "ÖLÇÜLEMEDİ" olur.
     */
    fun attachTelemetry(source: TelemetrySource?) {
        telemetryJob?.cancel()
        telemetryJob = source?.let { s -> scope.launch { s.lines.collect { onLine(it, fromFake = false) } } }
    }

    fun select(task: TaskType) = scope.launch {
        if (session.select(task)) _live.update { LiveState(phase = session.phase, task = task) }
    }

    /** "Testi Başlat": süre, kayıt, ölçüm ve kamera kaydı bu anda başlar. */
    fun start(task: TaskType) {
        val now = SystemClock.elapsedRealtime()
        // Önceki testin "değerlendirildi" durumu yeni Canlı izleme ekranını hemen Sonuç'a atmasın.
        _live.value = LiveState(phase = SessionPhase.TASK_SELECTED, task = task)
        val wall = System.currentTimeMillis()
        vision.startSession(recordVideo = true)
        vision.ensureSession(recordVideo = true)
        scope.launch {
            session.select(task)
            if (!session.start(now)) return@launch
            val id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(wall)) + "_" + UUID.randomUUID().toString().take(6)
            sessionId = id
            log = SessionLog.create(root, id)
            lastLogged = null
            val vs = vision.state.value
            log!!.append(EventType.TEST_STARTED, now, mapOf(
                "task" to task.name,
                "wall_ms" to wall,
                "wall_text" to SimpleDateFormat("d MMMM yyyy HH:mm:ss", Locale.forLanguageTag("tr")).format(Date(wall)),
                "device" to "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                "app_version" to appVersion(),
                "fake_vision" to _fake.value?.name,
                "fake_telemetry" to (_fake.value != null),
                "camera" to mapOf(
                    "height_cm" to vs.setup?.camera?.heightCm,
                    "tilt_deg" to vs.setup?.camera?.tiltDownDeg,
                    "distance_cm" to vs.setup?.camera?.distanceToStationCm,
                    "marker_use" to vs.markerUse.name,
                    "calibration" to vs.intrinsics?.source,
                    "analysis_size" to vs.analysisSize?.let { "${it.width}x${it.height}" },
                ),
            ))
            _result.value = null
            _live.update { LiveState(phase = session.phase, task = task) }
            // Sahte senaryoda robot satırları da sahte kaynaktan gelir (gerçek ayrıştırıcıdan geçer).
            _fake.value?.let { sc ->
                val src = ScriptedTelemetrySource(scope, SystemClock::elapsedRealtime, sc)
                fakeTelemetry = src
                fakeTelemetryJob = scope.launch(start = CoroutineStart.UNDISPATCHED) { src.lines.collect { onLine(it, fromFake = true) } }
                src.start()
            }
        }
    }

    /** "Testi Bitir" (ya da ekrandan çıkış). Test sürmüyorsa bir şey yapmaz. */
    fun finish(automatic: Boolean = false) = scope.launch { finishInternal(SystemClock.elapsedRealtime(), automatic) }

    private suspend fun finishInternal(now: Long, automatic: Boolean) {
        if (!session.finish(now, automatic)) return
        fakeTelemetry?.stop(); fakeTelemetry = null
        fakeTelemetryJob?.cancel(); fakeTelemetryJob = null
        _live.update { it.copy(phase = session.phase, elapsedMs = session.elapsedMs(now)) }
        val stop = vision.stopSessionAndWait()
        val l = log ?: return
        val videoHash = stop.video?.takeIf { it.exists() }?.let { HashChain.sha256File(it) }
        val vs = stop.summary
        l.append(EventType.TEST_ENDED, now, mapOf(
            "duration_ms" to session.elapsedMs(now),
            "automatic" to automatic,
            "video_file" to stop.video?.absolutePath,
            "video_sha256" to videoHash,
            "vision_dir" to stop.dir?.absolutePath,
            "vision" to vs?.let {
                mapOf(
                    "frames" to it.frames, "reliable_frames" to it.reliableFrames, "predicted_frames" to it.predictedFrames,
                    "lost_frames" to it.lostFrames, "vision_lost_events" to it.visionLostEvents,
                    "longest_gap_ms" to it.longestGapMs, "mean_fps" to it.meanFps, "mean_latency_ms" to it.meanLatencyMs,
                )
            },
        ))
        val e = session.evaluate() ?: return
        l.append(EventType.DECISION, now, decisionBody(e, automatic))
        val stored = RecordStore.load(root, l.sessionId)
        val report = stored?.let { runCatching { writeReport(it) }.getOrNull() }
        stored?.let { _result.value = ResultView(it.sessionId, resultUi(it), report) }
        _live.update { it.copy(phase = session.phase) }
    }

    fun addNote(text: String) = scope.launch {
        val id = _result.value?.sessionId ?: return@launch
        val l = if (log?.sessionId == id) log!! else SessionLog.reopen(root, id) ?: return@launch
        l.append(EventType.NOTE, SystemClock.elapsedRealtime(), mapOf("text" to text, "wall_ms" to System.currentTimeMillis()))
        RecordStore.load(root, id)?.let { s -> _result.value = ResultView(id, resultUi(s), writeReport(s)) }
    }

    fun loadHistory() = scope.launch {
        _history.value = RecordStore.list(root).mapNotNull { s ->
            val start = s.payloadOf(EventType.TEST_STARTED) ?: return@mapNotNull null
            val decision = s.payloadOf(EventType.DECISION)
            HistoryRow(
                sessionId = s.sessionId,
                dateText = start.optString("wall_text"),
                task = runCatching { TaskType.valueOf(start.getString("task")) }.getOrNull() ?: return@mapNotNull null,
                verdict = if (decision?.optString("verdict") == Verdict.PASSED.name) Verdict.PASSED else Verdict.FAILED,
                integrity = if (s.verified) Integrity.VERIFIED else Integrity.BROKEN,
            )
        }
    }

    /** Geçmişten bir oturumu Sonuç ekranında açar. */
    fun openStored(sessionId: String) = scope.launch {
        val s = RecordStore.load(root, sessionId) ?: return@launch
        if (s.payloadOf(EventType.DECISION) == null) return@launch
        // Rapor her açılışta kayıttan yeniden üretilir: bütünlük satırı kaydın o anki durumunu gösterir.
        val report = runCatching { writeReport(s) }.getOrNull() ?: File(s.dir, "report.pdf").takeIf { it.exists() }
        _result.value = ResultView(sessionId, resultUi(s), report)
    }

    /** Raporu telefonun varsayılan PDF görüntüleyicisinde açan istek. */
    fun viewIntent(): Intent? {
        val f = _result.value?.reportFile ?: return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Raporu paylaşma niyeti (PDF). */
    fun shareIntent(): Intent? {
        val f = _result.value?.reportFile ?: return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Raporu paylaş",
        )
    }

    // --- Veri akışı ---------------------------------------------------------------------------

    private fun onVision(s: VisionSample) {
        if (!session.onVision(s)) return
        _live.update { it.copy(vision = s) }
        // Kayda: durum değişince ve en çok 5 Hz.
        val prev = lastLogged
        val changed = prev == null || prev.motion != s.motion || prev.direction != s.direction ||
            prev.boxOnRobot != s.boxOnRobot || prev.docked != s.docked || prev.visionLost != s.visionLost
        if (changed || s.atElapsedMs - lastVisionLogMs >= 200) {
            lastVisionLogMs = s.atElapsedMs
            lastLogged = s
            log?.append(EventType.VISION, s.atElapsedMs, mapOf(
                "x_m" to s.positionM?.x, "y_m" to s.positionM?.y, "heading_deg" to s.headingDeg,
                "motion" to s.motion?.name, "direction" to s.direction?.name,
                "distance_m" to s.distanceTravelledM, "progress_m" to s.progressM, "turn_deg" to s.headingChangeDeg,
                "box_on_robot" to s.boxOnRobot, "box_distance_m" to s.boxDistanceM, "docked" to s.docked,
                "marker_visible" to s.markerVisible, "predicted" to s.predicted, "vision_lost" to s.visionLost,
            ))
        }
    }

    /** Gelen satır: geçerliyse telemetri, bozuksa kayda MALFORMED_LINE (kopma sayılmaz). */
    private fun onLine(l: ReceivedLine, fromFake: Boolean) {
        // Sahte senaryo seçiliyken gerçek robot satırları teste karışmaz.
        if (_fake.value != null && !fromFake) return
        when (val r = l.result) {
            is ParseResult.Ok -> onTelemetry(r.sample)
            is ParseResult.Malformed -> if (session.onMalformedLine(l.atElapsedMs)) {
                log?.append(EventType.MALFORMED_LINE, l.atElapsedMs, mapOf("text" to r.line.take(160), "reason" to r.reason.name))
            }
        }
    }

    private fun onTelemetry(s: TelemetrySample) {
        _live.update { it.copy(tiltDeg = s.tiltDeg, batteryPct = s.batteryPct, batteryMv = s.batteryMv) }
        if (!session.onTelemetry(s)) return
        _live.update { it.copy(recovering = session.recovery.recovering) }
        log?.append(EventType.TELEMETRY, s.receivedAtElapsedMs, mapOf(
            "seq" to s.seq, "t_ms" to s.robotTimeMs, "battery_pct" to s.batteryPct, "tilt_deg" to s.tiltDeg, "battery_mv" to s.batteryMv,
        ))
    }

    private suspend fun tick() {
        if (session.phase != SessionPhase.RUNNING) return
        val now = SystemClock.elapsedRealtime()
        _fake.value?.let { onVision(FakeVisionSource.sample(it, session.elapsedMs(now), now)) }
        _live.update { it.copy(elapsedMs = session.elapsedMs(now)) }
        if (session.autoEndDue(now)) finishInternal(now, automatic = true)
    }

    // --- Karar, sonuç ve rapor ----------------------------------------------------------------

    private fun decisionBody(e: Evaluation, automatic: Boolean): Map<String, Any?> {
        val tel = session.telemetrySamples
        val stats = linkStats(session.lineArrivalTimes, tel.map { it.s.seq }, e.durationMs, session.malformedLines)
        return mapOf(
            "task" to session.task!!.name,
            "verdict" to e.verdict.name,
            "duration_ms" to e.durationMs,
            "finished_automatically" to automatic,
            "criteria" to e.criteria.map { mapOf("name" to it.name, "measured" to it.measured, "threshold" to it.threshold, "status" to it.status.name) },
            "distance_m" to e.distanceM, "heading_change_deg" to e.headingChangeDeg,
            "final_x_m" to e.finalPositionM?.x, "final_y_m" to e.finalPositionM?.y,
            "vision_lost_fraction" to e.visionLostFraction,
            "box_dropped_ms" to e.boxDroppedAtMs,
            "box_seen" to session.data(session.endMs ?: 0).vision.any { it.s.boxOnRobot != null }, "docked_ms" to e.dockedAtMs, "charge_start_ms" to e.chargeStartAtMs,
            "max_abs_tilt_deg" to e.maxAbsTiltDeg,
            "battery_start_pct" to tel.firstOrNull()?.s?.batteryPct, "battery_end_pct" to tel.lastOrNull()?.s?.batteryPct,
            "recoveries" to session.recovery.recoveries,
            "stats" to mapOf(
                "gap_count" to stats.gapCount, "longest_gap_ms" to stats.longestGapMs, "lost_lines" to stats.lostLines,
                "malformed_lines" to stats.malformedLines, "mean_interval_ms" to stats.meanIntervalMs, "lines" to tel.size,
            ),
            "timeline" to timeline(e),
        )
    }

    /** Olay zaman çizelgesi: hareket durumu, görüş kaybı, kutu ve yerleşme değişimleri. */
    private fun timeline(e: Evaluation): List<List<Any?>> {
        val out = ArrayList<List<Any?>>()
        out += listOf(0L, "Test başladı")
        val v = session.data(session.endMs ?: 0).vision
        var prev: VisionSample? = null
        for (x in v) {
            val s = x.s
            if (prev == null || s.motion != prev.motion || s.direction != prev.direction) {
                out += listOf(x.t, motionText(s.motion, s.direction))
            }
            if (prev != null && s.visionLost != prev.visionLost) out += listOf(x.t, if (s.visionLost) "Görüş kaybı" else "Robot yeniden görüldü")
            if (s.boxOnRobot != null && s.boxOnRobot != prev?.boxOnRobot) out += listOf(x.t, if (s.boxOnRobot) "Kutu robot üzerinde" else "Kutu robottan uzak (düştü)")
            if (s.docked == true && prev?.docked != true) out += listOf(x.t, "İstasyona yerleşti")
            prev = s
        }
        e.chargeStartAtMs?.let { out += listOf(it, "Şarj başladı") }
        out += listOf(e.durationMs, "Test bitti")
        // Çok kısa titremeler raporu boğmasın: en çok 60 satır.
        return out.sortedBy { (it[0] as Number).toLong() }.let { if (it.size > 60) it.take(59) + listOf(it.last()) else it }
    }

    private fun motionText(m: MotionState?, d: Direction?): String = when (m) {
        null -> "Hareket bilinmiyor"
        MotionState.STATIC -> "Duruyor"
        MotionState.MOVING -> "Hareket ediyor · " + if (d == Direction.BACKWARD) "geri" else "ileri"
        MotionState.TURNING -> "Dönüyor · " + if (d == Direction.RIGHT) "sağa" else "sola"
    }

    private fun resultUi(s: StoredSession): ResultUiState {
        val d = s.payloadOf(EventType.DECISION)!!
        val st = d.optJSONObject("stats")
        return ResultUiState(
            task = TaskType.valueOf(d.getString("task")),
            verdict = Verdict.valueOf(d.getString("verdict")),
            durationMs = d.getLong("duration_ms"),
            criteria = d.getJSONArray("criteria").objects().map {
                CriterionRow(it.getString("name"), it.getString("measured"), it.getString("threshold"), CriterionStatus.valueOf(it.getString("status")))
            },
            stats = LinkStats(
                gapCount = st?.optInt("gap_count") ?: 0,
                longestGapMs = st?.optLong("longest_gap_ms") ?: 0,
                lostLines = st?.optInt("lost_lines") ?: 0,
                malformedLines = st?.optInt("malformed_lines") ?: 0,
                meanIntervalMs = st?.optLongOrNull("mean_interval_ms"),
            ),
            batteryStartPct = d.optIntOrNull("battery_start_pct"),
            batteryEndPct = d.optIntOrNull("battery_end_pct"),
            maxAbsTiltDeg = d.optDoubleOrNull("max_abs_tilt_deg")?.toFloat(),
        )
    }

    private fun writeReport(s: StoredSession): File {
        val start = s.payloadOf(EventType.TEST_STARTED)!!
        val ended = s.payloadOf(EventType.TEST_ENDED)
        val d = s.payloadOf(EventType.DECISION)!!
        val task = TaskType.valueOf(d.getString("task"))
        val cam = start.optJSONObject("camera")
        val st = d.optJSONObject("stats")
        val m = { v: Double? -> v?.let { "%.2f m".format(Locale.forLanguageTag("tr"), it) } ?: "—" }
        val sec = { v: Long? -> v?.let { "%.1f s".format(Locale.forLanguageTag("tr"), it / 1000.0) } ?: "—" }
        val data = ReportData(
            title = "Test raporu",
            task = taskTitle(task),
            sessionId = s.sessionId,
            startText = start.optString("wall_text"),
            device = start.optString("device"),
            appVersion = start.optString("app_version"),
            passed = d.getString("verdict") == Verdict.PASSED.name,
            criteria = d.getJSONArray("criteria").objects().map {
                val status = it.getString("status")
                ReportCriterion(
                    it.getString("name"), it.getString("measured"), it.getString("threshold"),
                    when (status) { "MET" -> "Sağlandı"; "NOT_MET" -> "Sağlanmadı"; else -> "Ölçülemedi" },
                    when (status) { "MET" -> true; "NOT_MET" -> false; else -> null },
                )
            },
            measurements = listOf(
                "Süre" to sec(d.getLong("duration_ms")) + if (d.optBoolean("finished_automatically")) " (otomatik bitiş)" else " (Testi Bitir)",
                "Kat edilen mesafe (net)" to m(d.optDoubleOrNull("distance_m")),
                "Yön değişimi" to (d.optDoubleOrNull("heading_change_deg")?.let { "%+.0f°".format(it) } ?: "—"),
                "Son konum (istasyona göre)" to (d.optDoubleOrNull("final_x_m")?.let { x -> "x ${m(x)}, y ${m(d.optDoubleOrNull("final_y_m"))}" } ?: "—"),
                "Kutu" to (d.optLongOrNull("box_dropped_ms")?.let { "düştü (${sec(it)})" }
                    ?: if (d.optBoolean("box_seen")) "düşmedi" else "kutu marker'ı görülmedi"),
                "Yerleşme" to (d.optLongOrNull("docked_ms")?.let { sec(it) } ?: "yok"),
                "Görüş kaybı oranı" to "%${"%.0f".format(100 * d.optDouble("vision_lost_fraction", 0.0))}",
            ),
            telemetry = listOf(
                "Satır sayısı" to (st?.optInt("lines")?.toString() ?: "0"),
                "Kopma sayısı / en uzun" to "${st?.optInt("gap_count") ?: 0} / ${sec(st?.optLong("longest_gap_ms"))}",
                "Kayıp / bozuk satır" to "${st?.optInt("lost_lines") ?: 0} / ${st?.optInt("malformed_lines") ?: 0}",
                "Ortalama satır aralığı" to (st?.optLongOrNull("mean_interval_ms")?.let { Formats.intervalValue(it) + " s" } ?: "—"),
                "Pil (başlangıç → bitiş)" to "${d.optIntOrNull("battery_start_pct")?.let { "%$it" } ?: "—"} → ${d.optIntOrNull("battery_end_pct")?.let { "%$it" } ?: "—"}",
                "En büyük |eğim|" to (d.optDoubleOrNull("max_abs_tilt_deg")?.let { "%.1f°".format(it) } ?: "—"),
                "Toparlanma" to "${d.optInt("recoveries")} kez",
            ),
            camera = listOfNotNull(
                start.optStringOrNull("fake_vision")?.let { "UYARI" to "Sahte senaryo ($it): görüntü ve robot verisi sahte; gerçek ölçüm değil" },
                cam?.let { "Telefon yerleşimi" to "${it.optDoubleOrNull("height_cm")?.let { h -> "%.0f cm yükseklik".format(h) } ?: "—"}, ${it.optDoubleOrNull("tilt_deg")?.let { t -> "%.0f° aşağı".format(t) } ?: "—"}" },
                cam?.let {
                    "Robot marker'ı" to when (it.optString("marker_use")) {
                        "SIDE_ONLY" -> "yalnız yan"; "TOP_ONLY" -> "yalnız üst"; else -> "yan + üst"
                    }
                },
                cam?.let { "Kamera ayarlaması" to it.optString("calibration") },
                ended?.optJSONObject("vision")?.let { v -> "Kare hızı" to "%.1f kare/s".format(v.optDouble("mean_fps")) },
                ended?.optStringOrNull("video_file")?.let { "Video" to File(it).name },
                ended?.optStringOrNull("video_sha256")?.let { "Video SHA-256" to it },
            ),
            timeline = d.optJSONArray("timeline")?.let { arr ->
                (0 until arr.length()).map { i -> val r = arr.getJSONArray(i); sec(r.getLong(0)) to r.getString(1) }
            } ?: emptyList(),
            notes = s.events.filter { it.type == EventType.NOTE }.mapNotNull { JSONObject(it.payload).optJSONObject("body")?.optString("text") },
            lastHash = s.events.lastOrNull()?.hash ?: "",
            verified = s.verified,
        )
        val f = File(s.dir, "report.pdf")
        ReportBuilder.write(data, f)
        return f
    }

    private fun taskTitle(t: TaskType) = when (t) {
        TaskType.STATIC_BALANCE -> "A · Statik denge"
        TaskType.GUIDE_FORWARD -> "B · İleri git ve dur"
        TaskType.GUIDE_BACKWARD -> "B · Geri git ve dur"
        TaskType.GUIDE_RIGHT -> "B · Sağa dönüş"
        TaskType.GUIDE_LEFT -> "B · Sola dönüş"
        TaskType.CHARGING -> "C · Şarj etme"
        TaskType.INTEGRATED -> "D · Bütünleşik görev"
    }

    private fun appVersion() = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    companion object {
        /**
         * Telemetri satırlarından bağlantı istatistiği (rapor özeti için). 2 s'yi aşan her boşluk
         * kopmadır; test başından ilk satıra ve son satırdan bitişe kadar olan boşluk da sayılır
         * (hiç veri gelmediyse bütün test tek bir kopmadır).
         */
        fun linkStats(times: List<Long>, seqs: List<Long>, durationMs: Long, malformed: Int = 0, gapMs: Long = 2_000): LinkStats {
            val pts = listOf(0L) + times + listOf(durationMs)
            val gaps = pts.zipWithNext { a, b -> b - a }.filter { it > gapMs }
            val lost = seqs.zipWithNext { a, b -> if (b > a + 1) (b - a - 1).toInt() else 0 }.sum()
            val mean = if (times.size >= 2) (times.last() - times.first()) / (times.size - 1) else null
            return LinkStats(gaps.size, gaps.maxOrNull() ?: 0, lost, malformed, mean)
        }
    }
}

// --- org.json yardımcıları -------------------------------------------------------------------

private fun StoredSession.payloadOf(type: String): JSONObject? =
    events.lastOrNull { it.type == type }?.let { JSONObject(it.payload).optJSONObject("body") }

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)
private fun JSONObject.optIntOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
private fun JSONObject.optDoubleOrNull(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k)
private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
