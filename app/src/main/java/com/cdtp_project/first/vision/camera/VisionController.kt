package com.cdtp_project.first.vision.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.cdtp_project.first.vision.RobotMarkerUse
import com.cdtp_project.first.vision.VisionConfig
import com.cdtp_project.first.vision.VisionSample
import com.cdtp_project.first.vision.VisionSource
import com.cdtp_project.first.vision.cv.CameraIntrinsics
import com.cdtp_project.first.vision.cv.CharucoCalibrator
import com.cdtp_project.first.vision.cv.MarkerPoseSolver
import com.cdtp_project.first.vision.logic.DockTarget
import com.cdtp_project.first.vision.logic.FrameResult
import com.cdtp_project.first.vision.logic.SessionSummary
import com.cdtp_project.first.vision.logic.SetupCheck
import com.cdtp_project.first.vision.logic.VisionEngine
import com.cdtp_project.first.vision.logic.activeRobotMarkers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/** Kamera kipi: ölçüm (marker'lar) ya da ayarlama (ChArUco tahtası). */
enum class CameraMode { MEASURE, CALIBRATE }

/** Ekranda çizilecek marker: rolü ve köşeleri (ham analiz tamponunda). */
enum class MarkerRole { ROBOT, STATION, BOX, BOARD, OTHER }

data class OverlayMarker(val id: Int, val role: MarkerRole, val corners: FloatArray)

/** Önizlemenin üstüne çizim için kare bilgisi. */
data class Overlay(val width: Int, val height: Int, val rotationDegrees: Int, val markers: List<OverlayMarker>)

/** Ekranların okuduğu görüntü işleme durumu. */
data class VisionUiState(
    val cameraReady: Boolean = false,
    val error: String? = null,
    val mode: CameraMode = CameraMode.MEASURE,
    val analysisSize: Size? = null,
    val intrinsics: CameraIntrinsics? = null,
    val intrinsicsFromPhone: Boolean = false,
    val markerUse: RobotMarkerUse = RobotMarkerUse.BOTH,
    val sample: VisionSample? = null,
    val last: FrameResult? = null,
    val setup: SetupCheck? = null,
    val running: Boolean = false,
    val recordingVideo: Boolean = false,
    val videoAvailable: Boolean = true,
    val sessionDir: String? = null,
    val summary: SessionSummary? = null,
    val summaryDir: String? = null,
    val fps: Double = 0.0,
    val latencyMs: Long? = null,
    /** Bir karenin işlenme süresi (tespit + poz + mantık). */
    val processingMs: Long? = null,
    val overlay: Overlay? = null,
    val focusLocked: Boolean = false,
    val dockTarget: DockTarget? = null,
    // Ayarlama
    val calibrationViews: Int = 0,
    val calibrationBoardVisible: Boolean = false,
    val calibrationBusy: Boolean = false,
    // Videodan işleme (geliştirici aracı)
    val fileProgress: String? = null,
)

/**
 * Görüntü işleme modülünün telefondaki çalışma zamanı: CameraX ile kamera önizlemesi, kare
 * analizi ve video kaydı; her kare OpenCV ile işlenip [VisionEngine]'e verilir.
 * Bütün işleme tek bir arka plan iş parçacığında yapılır (ana iş parçacığı yorulmaz).
 * Uygulamanın geri kalanına [samples] (VisionSource) ve [state] ile açılır.
 */
class VisionController(private val context: Context, private val cfg: VisionConfig) : VisionSource {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "vision") }
    private val store = CalibrationStore(context)
    private val _state = MutableStateFlow(VisionUiState(markerUse = cfg.robotMarkerUse))
    val state: StateFlow<VisionUiState> = _state.asStateFlow()
    private val _samples = MutableSharedFlow<VisionSample>(extraBufferCapacity = 64)
    override val samples: SharedFlow<VisionSample> = _samples

    private var openCvReady = false
    private var solver: MarkerPoseSolver? = null
    private var engine = VisionEngine(cfg)
    private var robotMarkers = activeRobotMarkers(cfg)
    private var calibrator: CharucoCalibrator? = null
    private var intrinsics: CameraIntrinsics? = null

    private var camera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var recorder: SessionRecorder? = null
    private var timebaseOffsetMs: Long? = null
    private var lastFrameMs: Long? = null
    private var fpsAvg = 0.0

    init {
        val saved = store.load()
        intrinsics = saved ?: CalibrationStore.FALLBACK
        _state.update {
            it.copy(intrinsics = intrinsics, intrinsicsFromPhone = saved != null, dockTarget = engine.dockTarget)
        }
    }

    private fun ensureOpenCv(): Boolean {
        if (!openCvReady) {
            openCvReady = OpenCVLoader.initLocal()
            if (openCvReady) solver = MarkerPoseSolver(cfg)
        }
        return openCvReady
    }

    // --- Kamera ------------------------------------------------------------------------------

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var preview: Preview? = null
    private var boundMode: CameraMode? = null
    private var currentSurface: Preview.SurfaceProvider? = null
    private var pendingUnbind: Runnable? = null

    /**
     * Bir ekran kamera önizlemesini gösterir. Kamera aynı kipte zaten açıksa yeniden açılmaz, yalnız
     * önizleme yüzeyi değişir; böylece Görev seçimi → Canlı izleme geçişinde ölçüm ve video kesilmez.
     * [owner] etkinliğin (Activity) yaşam döngüsüdür: uygulama arka plana geçince kamera kapanır.
     */
    fun attach(owner: LifecycleOwner, surface: Preview.SurfaceProvider, mode: CameraMode) {
        pendingUnbind?.let { main.removeCallbacks(it) }
        pendingUnbind = null
        currentSurface = surface
        val p = preview
        if (p != null && camera != null && boundMode == mode && boundOwner === owner) {
            p.surfaceProvider = surface
            return
        }
        bind(owner, surface, mode)
    }

    private var boundOwner: LifecycleOwner? = null
    private var analysisUseCase: ImageAnalysis? = null

    /** Ekran döndüğünde çağrılır: önizleme, analiz ve video yönü güncellenir (kamera kapanmaz). */
    fun setDisplayRotation(rotation: Int) {
        preview?.targetRotation = rotation
        analysisUseCase?.targetRotation = rotation
        videoCapture?.targetRotation = rotation
    }

    /** Ekran kapanınca çağrılır. Kısa süre içinde başka bir ekran önizlemeyi almazsa kamera kapanır. */
    fun detach(surface: Preview.SurfaceProvider) {
        if (currentSurface !== surface) return
        val r = Runnable { pendingUnbind = null; unbind() }
        pendingUnbind = r
        main.postDelayed(r, 800)
    }

    /** Kamerayı yaşam döngüsüne bağlar. [previewSurface]: PreviewView.surfaceProvider. */
    private fun bind(owner: LifecycleOwner, previewSurface: Preview.SurfaceProvider, mode: CameraMode) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            worker.execute { if (!ensureOpenCv()) _state.update { it.copy(error = "OpenCV yüklenemedi.") } }
            if (mode == CameraMode.CALIBRATE) worker.execute { calibrator = CharucoCalibrator(cfg) }
            val selector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(cfg.analysisWidth, cfg.analysisHeight),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    ),
                )
                .build()
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build())
                .build().also { it.surfaceProvider = previewSurface }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(selector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
            analysis.setAnalyzer(worker) { image -> onFrame(image, mode) }
            this.preview = preview
            boundMode = mode
            boundOwner = owner
            analysisUseCase = analysis

            provider.unbindAll()
            val video = if (mode == CameraMode.MEASURE) {
                VideoCapture.withOutput(
                    Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.FHD)).build(),
                )
            } else null
            camera = try {
                val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis)
                video?.let { group.addUseCase(it) }
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group.build()).also {
                    videoCapture = video
                    _state.update { s -> s.copy(videoAvailable = video != null) }
                }
            } catch (e: Exception) {
                // Bu telefonda üç akış birlikte açılamıyorsa video kaydı olmadan sürdür.
                provider.unbindAll()
                videoCapture = null
                _state.update { s -> s.copy(videoAvailable = false) }
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
            _state.update { it.copy(cameraReady = true, mode = mode, focusLocked = false, error = null) }
        }, ContextCompat.getMainExecutor(context))
    }

    /** Dokunulan noktada odak ve pozlamayı kilitler (ayarlama ile ölçüm aynı odakta olmalı). */
    fun lockFocus(point: MeteringPoint) {
        val cam = camera ?: return
        cam.cameraControl.startFocusAndMetering(
            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .disableAutoCancel().build(),
        )
        _state.update { it.copy(focusLocked = true) }
    }

    private fun unbind() {
        worker.execute {
            if (engine.running) finishSession()
        }
        recording?.stop(); recording = null
        runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        camera = null
        preview = null
        boundMode = null
        boundOwner = null
        analysisUseCase = null
        currentSurface = null
        _state.update { it.copy(cameraReady = false, recordingVideo = false, overlay = null) }
    }

    private fun frameTimeMs(image: ImageProxy): Long {
        val tsMs = image.imageInfo.timestamp / 1_000_000
        if (timebaseOffsetMs == null) {
            val real = SystemClock.elapsedRealtime()
            val up = SystemClock.uptimeMillis()
            timebaseOffsetMs = when {
                abs(real - tsMs) < 2_000 -> 0L
                abs(up - tsMs) < 2_000 -> real - up
                else -> real - tsMs
            }
        }
        return tsMs + timebaseOffsetMs!!
    }

    private fun onFrame(image: ImageProxy, mode: CameraMode) {
        try {
            if (!ensureOpenCv()) return
            val atMs = frameTimeMs(image)
            val w = image.width
            val h = image.height
            val plane = image.planes[0]
            val gray = Mat(h, w, CvType.CV_8UC1, plane.buffer, plane.rowStride.toLong())
            try {
                if (mode == CameraMode.CALIBRATE) calibrationFrame(gray, w, h, image.imageInfo.rotationDegrees)
                else measureFrame(gray, atMs, w, h, image.imageInfo.rotationDegrees)
            } finally {
                gray.release()
            }
        } catch (e: Exception) {
            _state.update { it.copy(error = "Kare işlenemedi: ${e.message}") }
        } finally {
            image.close()
        }
    }

    private fun intrinsicsFor(w: Int, h: Int): CameraIntrinsics? {
        val c = intrinsics ?: return null
        if (c.width == w && c.height == h) return c
        if (abs(c.width.toDouble() / c.height - w.toDouble() / h) > 0.01) return null
        return c.scaledTo(w, h)
    }

    private fun measureFrame(gray: Mat, atMs: Long, w: Int, h: Int, rotation: Int) {
        val intr = intrinsicsFor(w, h)
        if (intr == null) {
            _state.update {
                it.copy(error = "Kamera ayarlaması ${it.intrinsics?.width}x${it.intrinsics?.height} için; " +
                    "analiz görüntüsü ${w}x$h. Kamera ayarlamasını bu uygulamada yeniden yapın.")
            }
            return
        }
        val s = solver!!
        val t0 = SystemClock.elapsedRealtime()
        val markers = s.detect(gray)
        val ref = engine.setup?.reference
        val camUp = ref?.camFromField?.axis(2)
        val obs = s.observe(atMs, markers, robotMarkers, intr, camUp)
        val now = SystemClock.elapsedRealtime()
        val latency = now - atMs
        val procMs = now - t0
        val result = engine.process(obs, latency)
        checkAutoRecorder()
        recorder?.write(result, markers, latency)
        lastFrameMs?.let { prev ->
            val dt = (atMs - prev).coerceAtLeast(1)
            fpsAvg = if (fpsAvg == 0.0) 1000.0 / dt else 0.9 * fpsAvg + 0.1 * (1000.0 / dt)
        }
        lastFrameMs = atMs
        _samples.tryEmit(result.sample)
        _state.update {
            it.copy(
                analysisSize = Size(w, h), sample = result.sample, last = result, setup = engine.setup,
                running = engine.running, fps = fpsAvg, latencyMs = latency, processingMs = procMs,
                overlay = Overlay(w, h, rotation, markers.map { (id, c) -> OverlayMarker(id, roleOf(id), c) }),
                error = null,
            )
        }
    }

    private fun roleOf(id: Int) = when (id) {
        in robotMarkers -> MarkerRole.ROBOT
        cfg.stationMarkerId, cfg.stationBackupMarkerId -> MarkerRole.STATION
        cfg.boxMarkerId -> MarkerRole.BOX
        else -> MarkerRole.OTHER
    }

    // --- Test oturumu ------------------------------------------------------------------------

    /**
     * Testi başlatır: kurulum kontrolü geçerse saha referansı dondurulur, kayıt klasörü açılır ve
     * istenirse video kaydı başlar. Sonuç [state].setup ile gelir.
     */
    fun startSession(recordVideo: Boolean) {
        worker.execute {
            val check = engine.start(lastFrameMs)
            if (!check.ok) {
                _state.update { it.copy(setup = check) }
                return@execute
            }
            openRecorder()
            if (recordVideo) startVideo()
            _state.update { it.copy(setup = check, running = true, summary = null) }
        }
    }

    /**
     * Canlı izleme ekranı için yedek: test henüz başlamadıysa kurulum geçer geçmez kendiliğinden
     * başlar. ("Testi Başlat" normalde [startSession]'ı çağırır; o zaman bu hiçbir şey yapmaz.)
     */
    fun ensureSession(recordVideo: Boolean) {
        worker.execute {
            if (engine.running) return@execute
            engine.autoStart = true
            pendingAutoRecorder = true
            pendingAutoVideo = recordVideo
        }
    }

    private var pendingAutoRecorder = false
    private var pendingAutoVideo = false

    fun stopSession() {
        worker.execute { finishSession() }
    }

    /** Test kaydının sonucu: özet, kayıt klasörü ve (çekildiyse) tamamlanmış video dosyası. */
    data class StopResult(val summary: SessionSummary?, val dir: File?, val video: File?)

    private var videoFinal: CompletableDeferred<File?>? = null

    /** Testi durdurur; video dosyası tamamen yazılana kadar (en çok 5 s) bekler. */
    suspend fun stopSessionAndWait(): StopResult {
        val done = CompletableDeferred<Pair<SessionSummary?, File?>>()
        worker.execute {
            val dir = recorder?.dir
            val summary = if (engine.running || recorder != null) finishSession() else null
            done.complete(summary to dir)
        }
        val (summary, dir) = done.await()
        val video = videoFinal?.let { withTimeoutOrNull(5_000) { it.await() } }
        videoFinal = null
        return StopResult(summary, dir, video)
    }

    private fun finishSession(): SessionSummary? {
        engine.autoStart = false
        pendingAutoRecorder = false
        val summary = engine.stop()
        recording?.stop(); recording = null
        val dir = recorder?.dir
        recorder?.finish(summary, intrinsics ?: CalibrationStore.FALLBACK, settingsJson())
        recorder = null
        _state.update {
            it.copy(running = false, recordingVideo = false, summary = summary, summaryDir = dir?.absolutePath)
        }
        return summary
    }

    private fun openRecorder() {
        val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val root = context.getExternalFilesDir("vision_sessions") ?: File(context.filesDir, "vision_sessions")
        recorder = SessionRecorder(File(root, name))
        _state.update { it.copy(sessionDir = recorder!!.dir.absolutePath) }
    }

    @SuppressLint("MissingPermission")
    private fun startVideo() {
        val vc = videoCapture ?: return
        val dir = recorder?.dir ?: return
        val pending = vc.output.prepareRecording(context, FileOutputOptions.Builder(File(dir, "video.mp4")).build())
        val withAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val done = CompletableDeferred<File?>()
        videoFinal = done
        val file = File(dir, "video.mp4")
        recording = (if (withAudio) pending.withAudioEnabled() else pending)
            .start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) done.complete(if (event.hasError()) null else file)
            }
        _state.update { it.copy(recordingVideo = true) }
    }

    private fun settingsJson() = JSONObject()
        .put("marker_use", _state.value.markerUse.name)
        .put("max_reprojection_error_px", cfg.maxReprojectionErrorPx)
        .put("corner_refinement", cfg.cornerRefinement)
        .put("dock_target", JSONObject().put("x_cm", engine.dockTarget.xCm).put("y_cm", engine.dockTarget.yCm)
            .put("heading_deg", engine.dockTarget.headingDeg))
        .put("analysis_size", _state.value.analysisSize?.let { "${it.width}x${it.height}" } ?: JSONObject.NULL)

    /** Robot konumunun hangi marker'lardan hesaplanacağını değiştirir (yalnız test sürmüyorken). */
    fun setMarkerUse(use: RobotMarkerUse) {
        worker.execute {
            if (engine.running) return@execute
            robotMarkers = activeRobotMarkers(cfg, use)
            _state.update { it.copy(markerUse = use) }
        }
    }

    /** Robotun şu anki konumunu yerleşme noktası yapar (istasyon gelene kadar test için). */
    fun setDockHere() {
        worker.execute {
            val m = _state.value.last?.let { it.track?.let { t -> Triple(t.xCm, t.yCm, t.headingDeg) } ?: it.measuredField }
                ?: return@execute
            engine.dockTarget = DockTarget(m.first, m.second, m.third)
            _state.update { it.copy(dockTarget = engine.dockTarget) }
        }
    }

    // Canlı izleme: kurulum geçince oturum kendiliğinden açılır; kayıt klasörünü o an aç.
    private fun checkAutoRecorder() {
        if (pendingAutoRecorder && engine.running && recorder == null) {
            pendingAutoRecorder = false
            openRecorder()
            if (pendingAutoVideo) startVideo()
            _state.update { it.copy(running = true, summary = null) }
        }
    }

    // --- Ayarlama ------------------------------------------------------------------------------

    private fun calibrationFrame(gray: Mat, w: Int, h: Int, rotation: Int) {
        val cal = calibrator ?: return
        val view = cal.detect(gray)
        if (view != null) cal.offer(view, w)
        _state.update {
            it.copy(
                analysisSize = Size(w, h),
                calibrationViews = cal.views.size,
                calibrationBoardVisible = view != null,
                overlay = Overlay(w, h, rotation, view?.let { v ->
                    listOf(OverlayMarker(-1, MarkerRole.BOARD, FloatArray(v.img.size * 2) { i ->
                        (if (i % 2 == 0) v.img[i / 2].x else v.img[i / 2].y).toFloat()
                    }))
                } ?: emptyList()),
            )
        }
    }

    fun resetCalibration() {
        worker.execute {
            calibrator = CharucoCalibrator(cfg)
            _state.update { it.copy(calibrationViews = 0) }
        }
    }

    /** Toplanan görüntülerle ayarlamayı hesaplar ve kaydeder. */
    fun computeCalibration(onDone: (CameraIntrinsics?) -> Unit) {
        _state.update { it.copy(calibrationBusy = true) }
        worker.execute {
            val cal = calibrator
            val size = _state.value.analysisSize
            val result = if (cal != null && size != null && cal.views.size >= 10) {
                runCatching { cal.calibrate(size.width, size.height) }.getOrNull()
            } else null
            if (result != null) {
                store.save(result)
                intrinsics = result
            }
            _state.update {
                it.copy(calibrationBusy = false, intrinsics = intrinsics, intrinsicsFromPhone = result != null || it.intrinsicsFromPhone)
            }
            ContextCompat.getMainExecutor(context).execute { onDone(result) }
        }
    }

    /** Telefondaki ayarlamayı siler; bilgisayardaki ayarlamaya dönülür. */
    fun forgetCalibration() {
        store.clear()
        intrinsics = CalibrationStore.FALLBACK
        _state.update { it.copy(intrinsics = intrinsics, intrinsicsFromPhone = false) }
    }

    // --- Videodan işleme (geliştirici aracı; rapor 4.1: aynı video telefonda ve bilgisayarda) ----

    /**
     * Uygulama klasöründeki test_videos klasöründeki mp4 dosyalarını kamera olmadan işler. Videolar kamera
     * uygulamasıyla çekildiği için bilgisayardaki ayarlama kullanılır. Kayıt, her video için
     * vision_sessions/<video adı>/ klasörüne yazılır.
     */
    fun processTestVideos() {
        worker.execute {
            if (!ensureOpenCv()) return@execute
            val inDir = context.getExternalFilesDir("test_videos") ?: return@execute
            val files = inDir.listFiles { f -> f.extension.lowercase() == "mp4" }?.sortedBy { it.name }.orEmpty()
            if (files.isEmpty()) {
                _state.update { it.copy(fileProgress = "test_videos klasöründe video yok: ${inDir.absolutePath}") }
                return@execute
            }
            // Her video iki ayarla işlenir: hızlı arama (ArUco3) açık ve kapalı; doğruluk ve hız karşılaştırması için.
            for (f in files) for (aruco3 in listOf(true, false)) processOneVideo(f, aruco3)
            _state.update { it.copy(fileProgress = "${files.size} video işlendi.") }
        }
    }

    private fun processOneVideo(file: File, aruco3: Boolean) {
        val retriever = MediaMetadataRetriever()
        val vcfg = cfg.copy(useAruco3Detection = aruco3)
        val vsolver = MarkerPoseSolver(vcfg)
        val localEngine = VisionEngine(cfg).apply { autoStart = true }
        val intr = CalibrationStore.FALLBACK
        val outRoot = context.getExternalFilesDir("vision_sessions") ?: return
        val rec = SessionRecorder(File(outRoot, file.nameWithoutExtension + if (aruco3) "_aruco3" else "_tam"))
        try {
            retriever.setDataSource(file.absolutePath)
            val count = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            val frameMs = if (count > 0) durationMs.toDouble() / count else 33.3
            val rgba = Mat()
            val gray = Mat()
            for (i in 0 until count) {
                val bmp: Bitmap = retriever.getFrameAtIndex(i) ?: continue
                Utils.bitmapToMat(bmp, rgba)
                bmp.recycle()
                Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
                val intrF = if (gray.cols() == intr.width) intr else intr.scaledTo(gray.cols(), gray.rows())
                val atMs = (i * frameMs).toLong()
                val t0 = SystemClock.elapsedRealtime()
                val markers = vsolver.detect(gray)
                val camUp = localEngine.setup?.reference?.camFromField?.axis(2)
                val obs = vsolver.observe(atMs, markers, robotMarkers, intrF, camUp)
                val res = localEngine.process(obs)
                // Videodan işlemede "gecikme" sütunu kare başına işlem süresidir (ms).
                rec.write(res, markers, SystemClock.elapsedRealtime() - t0)
                if (i % 30 == 0) _state.update { it.copy(fileProgress = "${file.name}: ${i + 1}/$count kare") }
            }
            rgba.release(); gray.release()
            rec.finish(localEngine.stop(), intr, settingsJson().put("source_video", file.name).put("aruco3", aruco3))
        } catch (e: Exception) {
            _state.update { it.copy(fileProgress = "${file.name}: hata ${e.message}") }
        } finally {
            retriever.release()
        }
    }

}
