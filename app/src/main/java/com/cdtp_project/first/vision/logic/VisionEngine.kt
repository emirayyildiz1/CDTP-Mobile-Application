package com.cdtp_project.first.vision.logic

import com.cdtp_project.first.vision.Direction
import com.cdtp_project.first.vision.MotionState
import com.cdtp_project.first.vision.PointM
import com.cdtp_project.first.vision.VisionConfig
import com.cdtp_project.first.vision.VisionSample
import com.cdtp_project.first.vision.geom.Pose
import com.cdtp_project.first.vision.geom.circularMeanDeg
import com.cdtp_project.first.vision.geom.headingDeg
import com.cdtp_project.first.vision.geom.median
import com.cdtp_project.first.vision.geom.wrapDeg
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Algılama katmanının bir karede bulduğu robot pozu (kamera çerçevesinde). */
data class RobotMeasurement(val camFromRobot: Pose, val reprojPx: Double, val markerIds: List<Int>)

/** Algılama katmanının bir kare için verdiği her şey. Pozlar kamera çerçevesinde, mm. */
data class FrameObservation(
    val atMs: Long,
    val visibleIds: Set<Int>,
    val robot: RobotMeasurement?,
    val station: List<Pair<Int, Pose>>,
    val camFromBox: Pose?,
)

/** Yerleşme noktası (istasyona göre, cm ve derece). */
data class DockTarget(val xCm: Double, val yCm: Double, val headingDeg: Double)

/** Bir karenin bütün sonucu: uygulamaya giden örnek + kayıt için ayrıntılar. */
data class FrameResult(
    val sample: VisionSample,
    /** Bu karede ölçülen (süzülmemiş) robot konumu: x cm, y cm, yön derece. */
    val measuredField: Triple<Double, Double, Double>?,
    val reprojPx: Double?,
    val robotMarkerIds: List<Int>,
    val outcome: MeasurementOutcome,
    val track: TrackState?,
    val boxFieldCm: Pair<Double, Double>?,
    /** Test sürüyor mu (değilse önizleme). */
    val running: Boolean,
    /** Test başından bu yana geçen süre (test sürmüyorsa `null`). */
    val sessionMs: Long?,
)

/** Hareket durumunun bir dilimi (özet için). */
data class MotionSegment(val startMs: Long, val endMs: Long, val motion: MotionState?, val direction: Direction?)

/** Zaman damgalı olay (kutu, yerleşme, görüş kaybı). */
data class TimedFlag(val atMs: Long, val value: Boolean)

/** Test sonu özeti. Süreler test başına göre ms. */
data class SessionSummary(
    val durationMs: Long,
    val frames: Int,
    val robotSeenFrames: Int,
    val reliableFrames: Int,
    val predictedFrames: Int,
    val lostFrames: Int,
    val rejectedJumps: Int,
    val visionLostEvents: Int,
    val longestGapMs: Long,
    val meanFps: Double,
    val meanLatencyMs: Double?,
    val maxLatencyMs: Long?,
    val startCm: Triple<Double, Double, Double>?,
    val endCm: Triple<Double, Double, Double>?,
    val netDistanceCm: Double?,
    val progressCm: Double?,
    val pathLengthCm: Double,
    val headingChangeDeg: Double?,
    val motionSegments: List<MotionSegment>,
    val boxEvents: List<TimedFlag>,
    val dockEvents: List<TimedFlag>,
    val reference: FieldReference,
    val setup: SetupCheck,
)

/**
 * Görüntü işleme hattının mantık katmanı (prototipteki measurement.py + iz takibi + İP3 olayları).
 * OpenCV kullanmaz: girdisi algılama katmanının pozlarıdır, çıktısı [VisionSample]'dır.
 *
 * İki kip vardır. Önizlemede son [VisionConfig.referenceWindowMs] içindeki karelerden kurulum
 * kontrolü sürekli güncellenir. [start] çağrılınca (kurulum geçtiyse) saha referansı dondurulur,
 * iz takibi, hareket durumu, kutu, yerleşme ve görev ölçümleri başlar; [stop] özeti verir.
 */
class VisionEngine(val cfg: VisionConfig) {
    var dockTarget = DockTarget(cfg.dockXCm, cfg.dockYCm, cfg.dockHeadingDeg)

    private val window = ArrayDeque<WindowFrame>()
    private var lastSetupAtMs: Long? = null
    var setup: SetupCheck? = null; private set

    private var session: Session? = null
    val running get() = session != null

    /** Kurulum geçer geçmez testi kendiliğinden başlatır (Canlı izleme ekranı için). */
    var autoStart = false

    fun process(obs: FrameObservation, latencyMs: Long? = null): FrameResult {
        // Kurulum penceresi
        window.addLast(WindowFrame(obs.atMs, obs.station, obs.robot != null))
        while (window.isNotEmpty() && obs.atMs - window.first().atMs > cfg.referenceWindowMs) window.removeFirst()
        if (session == null && (lastSetupAtMs == null || obs.atMs - lastSetupAtMs!! >= 200)) {
            setup = setupCheck(window.toList(), cfg)
            lastSetupAtMs = obs.atMs
            if (autoStart && setup!!.ok && windowFull()) start(obs.atMs)
        }

        val s = session
        val reference = s?.reference ?: setup?.reference
        val reliable = obs.robot?.takeIf { it.reprojPx <= cfg.maxReprojectionErrorPx }
        val measured = if (reference != null && reliable != null) {
            val fr = reference.fieldFromCam * reliable.camFromRobot
            Triple(fr.t[0] / 10.0, fr.t[1] / 10.0, headingDeg(fr.r))
        } else null
        val box = if (reference != null && obs.camFromBox != null) {
            val fb = reference.fieldFromCam * obs.camFromBox
            fb.t[0] / 10.0 to fb.t[1] / 10.0
        } else null

        if (s == null) {
            // Önizleme: ham ölçüm gösterilir, iz ve görev ölçümleri yok.
            val sample = VisionSample(
                atElapsedMs = obs.atMs, motion = null, direction = null,
                positionM = measured?.let { PointM((it.first / 100).toFloat(), (it.second / 100).toFloat()) },
                headingDeg = measured?.third?.toFloat(),
                distanceTravelledM = null, docked = null, boxOnRobot = null,
                markerVisible = measured != null,
            )
            return FrameResult(sample, measured, obs.robot?.reprojPx, obs.robot?.markerIds.orEmpty(),
                MeasurementOutcome.NONE, null, box, running = false, sessionMs = null)
        }
        return s.step(obs, measured, box, latencyMs)
    }

    private fun windowFull() = window.size > 1 && window.last().atMs - window.first().atMs >= cfg.referenceWindowMs * 0.9

    /** Testi başlatır. Kurulum geçmediyse başlatmaz ve kontrol sonucunu döndürür. */
    fun start(atMs: Long? = null): SetupCheck {
        val check = setupCheck(window.toList(), cfg)
        setup = check
        if (check.ok && check.reference != null) {
            session = Session(check, atMs ?: window.lastOrNull()?.atMs ?: 0L)
        }
        return check
    }

    /** Testi bitirir ve özeti döndürür (test sürmüyorsa `null`). */
    fun stop(): SessionSummary? {
        val s = session ?: return null
        session = null
        return s.summary()
    }

    private inner class Session(val setupAtStart: SetupCheck, val startMs: Long) {
        val reference = setupAtStart.reference!!
        val tracker = RobotTracker(cfg)
        val classifier = MotionClassifier(cfg)

        var frames = 0; var robotSeen = 0; var reliableFrames = 0; var predicted = 0; var lost = 0
        var rejected = 0; var lostEvents = 0; var longestGap = 0L
        var lastMs = startMs
        val latencies = ArrayList<Long>()

        // Başlangıç konumu
        val startSamples = ArrayList<Triple<Double, Double, Double>>()
        var start: Triple<Double, Double, Double>? = null
        var cumHeading = 0.0
        var cumAtStart = 0.0
        var prevHeading: Double? = null
        var pathLength = 0.0
        var prevPos: Pair<Double, Double>? = null
        var last: TrackState? = null

        // Olaylar
        val segments = ArrayList<MotionSegment>()
        var segMotion: MotionState? = null; var segDir: Direction? = null; var segStart = 0L; var segOpen = false
        var wasLost = false

        var boxSeen: Pair<Double, Double>? = null
        var boxState: Boolean? = null; var boxCandidate: Boolean? = null; var boxCandidateSince = 0L
        val boxEvents = ArrayList<TimedFlag>()

        var dockSettledSince: Long? = null
        var docked: Boolean? = null
        val dockEvents = ArrayList<TimedFlag>()

        fun step(obs: FrameObservation, meas: Triple<Double, Double, Double>?, box: Pair<Double, Double>?, latencyMs: Long?): FrameResult {
            val t = obs.atMs - startMs
            frames++
            if (obs.robot != null) robotSeen++
            if (meas != null) reliableFrames++
            latencyMs?.let { latencies += it }

            val track = tracker.step(obs.atMs, meas)
            val outcome = tracker.lastOutcome
            if (outcome == MeasurementOutcome.REJECTED_JUMP) rejected++
            if (track != null && !track.measured) predicted++
            if (track == null) lost++
            if (track != null) longestGap = maxOf(longestGap, track.sinceMeasurementMs)
            val isLost = track == null
            if (isLost && !wasLost && frames > 1) lostEvents++
            wasLost = isLost

            // Başlangıç konumu: ilk ölçümlerin ortancası
            if (start == null && meas != null && t <= cfg.startPoseWindowMs) startSamples += meas
            if (start == null && startSamples.isNotEmpty() && (t > cfg.startPoseWindowMs)) {
                start = Triple(
                    median(startSamples.map { it.first }), median(startSamples.map { it.second }),
                    circularMeanDeg(startSamples.map { it.third }),
                )
                cumAtStart = cumHeading
            }
            if (start == null && startSamples.isEmpty() && meas != null && t > cfg.startPoseWindowMs) {
                start = meas; cumAtStart = cumHeading
            }

            // Sarılmamış yön değişimi
            if (track != null) {
                prevHeading?.let { cumHeading += wrapDeg(track.headingDeg - it) }
                prevHeading = track.headingDeg
            } else prevHeading = null

            val mc = classifier.step(obs.atMs, track)
            if (track != null && mc?.motion == MotionState.MOVING) {
                prevPos?.let { pathLength += hypot(track.xCm - it.first, track.yCm - it.second) }
            }
            prevPos = track?.let { it.xCm to it.yCm }

            // Hareket dilimleri
            if (!segOpen || mc?.motion != segMotion || mc?.direction != segDir) {
                if (segOpen) segments += MotionSegment(segStart, t, segMotion, segDir)
                segMotion = mc?.motion; segDir = mc?.direction; segStart = t; segOpen = true
            }

            // Kutu (rapor 3.2)
            if (box != null) boxSeen = box
            val boxDist = if (track != null && boxSeen != null) hypot(track.xCm - boxSeen!!.first, track.yCm - boxSeen!!.second) else null
            if (boxDist != null) {
                val raw = boxDist <= cfg.boxOffRobotCm
                if (boxState == null) { boxState = raw; boxEvents += TimedFlag(t, raw) }
                else if (raw == boxState) boxCandidate = null
                else {
                    if (raw != boxCandidate) { boxCandidate = raw; boxCandidateSince = t }
                    if (t - boxCandidateSince >= cfg.boxHoldMs) {
                        boxState = raw; boxCandidate = null; boxEvents += TimedFlag(t, raw)
                    }
                }
            }

            // Yerleşme (rapor 3.3)
            if (track != null) {
                val d = dockTarget
                val inZone = hypot(track.xCm - d.xCm, track.yCm - d.yCm) <= cfg.dockRadiusCm &&
                    abs(wrapDeg(track.headingDeg - d.headingDeg)) <= cfg.dockHeadingTolDeg
                val settled = inZone && mc?.motion == MotionState.STATIC
                dockSettledSince = if (settled) (dockSettledSince ?: obs.atMs) else null
                val now = dockSettledSince != null && obs.atMs - dockSettledSince!! >= cfg.dockSettleMs
                if (docked != now) dockEvents += TimedFlag(t, now)
                docked = now
            } else docked = null

            last = track ?: last
            lastMs = obs.atMs

            val st = start
            val net = if (track != null && st != null) hypot(track.xCm - st.first, track.yCm - st.second) else null
            val progress = if (track != null && st != null) {
                val h = Math.toRadians(st.third)
                (track.xCm - st.first) * cos(h) + (track.yCm - st.second) * sin(h)
            } else null
            val headingChange = if (track != null && st != null) cumHeading - cumAtStart else null

            val sample = VisionSample(
                atElapsedMs = obs.atMs,
                motion = mc?.motion,
                direction = mc?.direction,
                positionM = track?.let { PointM((it.xCm / 100).toFloat(), (it.yCm / 100).toFloat()) },
                headingDeg = track?.headingDeg?.toFloat(),
                distanceTravelledM = net?.let { (it / 100).toFloat() },
                docked = docked,
                boxOnRobot = if (track != null) boxState else null,
                markerVisible = track?.measured == true,
                predicted = track != null && !track.measured,
                visionLost = track == null,
                headingChangeDeg = headingChange?.toFloat(),
                progressM = progress?.let { (it / 100).toFloat() },
                boxDistanceM = boxDist?.let { (it / 100).toFloat() },
            )
            return FrameResult(sample, meas, obs.robot?.reprojPx, obs.robot?.markerIds.orEmpty(), outcome, track, box,
                running = true, sessionMs = t)
        }

        fun summary(): SessionSummary {
            val duration = lastMs - startMs
            if (segOpen) segments += MotionSegment(segStart, duration, segMotion, segDir)
            val end = last?.let { Triple(it.xCm, it.yCm, it.headingDeg) }
            val st = start
            return SessionSummary(
                durationMs = duration,
                frames = frames,
                robotSeenFrames = robotSeen,
                reliableFrames = reliableFrames,
                predictedFrames = predicted,
                lostFrames = lost,
                rejectedJumps = rejected,
                visionLostEvents = lostEvents,
                longestGapMs = longestGap,
                meanFps = if (duration > 0) (frames - 1) * 1000.0 / duration else 0.0,
                meanLatencyMs = latencies.takeIf { it.isNotEmpty() }?.average(),
                maxLatencyMs = latencies.maxOrNull(),
                startCm = st,
                endCm = end,
                netDistanceCm = if (st != null && end != null) hypot(end.first - st.first, end.second - st.second) else null,
                progressCm = if (st != null && end != null) {
                    val h = Math.toRadians(st.third)
                    (end.first - st.first) * cos(h) + (end.second - st.second) * sin(h)
                } else null,
                pathLengthCm = pathLength,
                headingChangeDeg = if (st != null && end != null) cumHeading - cumAtStart else null,
                motionSegments = segments.filter { it.endMs > it.startMs },
                boxEvents = boxEvents,
                dockEvents = dockEvents,
                reference = reference,
                setup = setupAtStart,
            )
        }
    }
}
