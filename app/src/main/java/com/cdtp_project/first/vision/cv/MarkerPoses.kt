package com.cdtp_project.first.vision.cv

import com.cdtp_project.first.vision.VisionConfig
import com.cdtp_project.first.vision.geom.Pose
import com.cdtp_project.first.vision.geom.dot
import com.cdtp_project.first.vision.geom.markerCorners3d
import com.cdtp_project.first.vision.logic.FrameObservation
import com.cdtp_project.first.vision.logic.RobotMeasurement
import org.opencv.calib3d.Calib3d
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.objdetect.ArucoDetector
import org.opencv.objdetect.DetectorParameters
import org.opencv.objdetect.Objdetect
import kotlin.math.abs
import kotlin.math.sqrt

/** Kamera iç parametreleri (ayarlama sonucu). Görüntü koordinatları ham analiz tamponundadır. */
data class CameraIntrinsics(
    val width: Int,
    val height: Int,
    val fx: Double, val fy: Double, val cx: Double, val cy: Double,
    val dist: DoubleArray,
    val rmsPx: Double?,
    val views: Int?,
    val source: String,
) {
    fun matK(): Mat = Mat(3, 3, CvType.CV_64F).apply {
        put(0, 0, fx, 0.0, cx, 0.0, fy, cy, 0.0, 0.0, 1.0)
    }

    fun matDist() = MatOfDouble(*dist)

    /** Başka bir çözünürlüğe ölçekler (en-boy oranı aynı olmalı). */
    fun scaledTo(w: Int, h: Int): CameraIntrinsics {
        val s = w.toDouble() / width
        return copy(width = w, height = h, fx = fx * s, fy = fy * s, cx = cx * s, cy = cy * s)
    }

    override fun equals(other: Any?) = other is CameraIntrinsics && width == other.width && height == other.height &&
        fx == other.fx && fy == other.fy && cx == other.cx && cy == other.cy && dist.contentEquals(other.dist) &&
        source == other.source

    override fun hashCode() = listOf(width, height, fx, fy, cx, cy, source).hashCode() * 31 + dist.contentHashCode()
}

/** OpenCV sözlük adını sabitine çevirir. */
fun dictionaryId(name: String): Int = Objdetect::class.java.getField(name).getInt(null)

fun refinementId(name: String): Int = Objdetect::class.java.getField("CORNER_REFINE_$name").getInt(null)

/**
 * Algılama katmanı (prototipteki detection.py): gri kare → marker köşeleri → kamera çerçevesinde
 * pozlar. Yalnız OpenCV'nin ana modülleri (objdetect/aruco, calib3d) kullanılır.
 */
class MarkerPoseSolver(private val cfg: VisionConfig) {
    private val detector = ArucoDetector(
        Objdetect.getPredefinedDictionary(dictionaryId(cfg.dictionary)),
        DetectorParameters().apply {
            set_cornerRefinementMethod(refinementId(cfg.cornerRefinement))
            set_useAruco3Detection(cfg.useAruco3Detection)
        },
    )

    /** Karedeki marker'lar: {id: köşeler [x0,y0,…,x3,y3]}. Aynı ID iki kez görülürse ilki alınır. */
    fun detect(gray: Mat): Map<Int, FloatArray> {
        val corners = ArrayList<Mat>()
        val ids = Mat()
        try {
            detector.detectMarkers(gray, corners, ids)
            val found = LinkedHashMap<Int, FloatArray>()
            for (i in 0 until ids.rows()) {
                val id = ids.get(i, 0)[0].toInt()
                if (id in found) continue
                val c = FloatArray(8)
                corners[i].get(0, 0, c)
                found[id] = c
            }
            return found
        } finally {
            ids.release(); corners.forEach { it.release() }
        }
    }

    /**
     * Bir karenin bütün pozları. [camUp]: saha "yukarı" yönünün kamera çerçevesindeki karşılığı
     * (referans varsa); tek marker'ın iki IPPE çözümünden doğrusunu seçmek için.
     */
    fun observe(
        atMs: Long,
        markers: Map<Int, FloatArray>,
        robotMarkers: Map<Int, Pose>,
        intr: CameraIntrinsics,
        camUp: DoubleArray?,
    ): FrameObservation {
        val k = intr.matK()
        val d = intr.matDist()
        try {
            val station = listOf(cfg.stationMarkerId, cfg.stationBackupMarkerId)
                .filter { it in markers }
                .map { it to solveMarker(markers.getValue(it), cfg.stationMarkerMm, k, d, null).first }
            val box = markers[cfg.boxMarkerId]?.let { solveMarker(it, cfg.boxMarkerMm, k, d, camUp).first }
            val robot = solveRobot(markers, robotMarkers, k, d, camUp)
            return FrameObservation(atMs, markers.keys, robot, station, box)
        } finally {
            k.release(); d.release()
        }
    }

    /** Tek kare marker için IPPE_SQUARE çözümleri, hataya göre sıralı. */
    fun candidates(corners: FloatArray, sizeMm: Double, k: Mat, d: MatOfDouble): List<Pair<Pose, Double>> {
        val obj = toObj(markerCorners3d(sizeMm))
        val img = toImg(corners)
        val rvecs = ArrayList<Mat>()
        val tvecs = ArrayList<Mat>()
        val errs = Mat()
        val rv = Mat(); val tv = Mat()
        try {
            Calib3d.solvePnPGeneric(obj, img, k, d, rvecs, tvecs, false, Calib3d.SOLVEPNP_IPPE_SQUARE, rv, tv, errs)
            return rvecs.indices.map { i -> toPose(rvecs[i], tvecs[i]) to errs.get(i, 0)[0] }.sortedBy { it.second }
        } finally {
            obj.release(); img.release(); errs.release(); rv.release(); tv.release()
            rvecs.forEach { it.release() }; tvecs.forEach { it.release() }
        }
    }

    /**
     * Tek marker pozu. Yukarı yön biliniyorsa iki IPPE çözümünden marker'ın "yukarı" ekseni
     * ([upInMarker]) ona en iyi uyanı seçilir; bilinmiyorsa hatası en küçük olan.
     */
    fun solveMarker(
        corners: FloatArray, sizeMm: Double, k: Mat, d: MatOfDouble, camUp: DoubleArray?,
        upInMarker: DoubleArray = doubleArrayOf(0.0, 0.0, 1.0),
    ): Pair<Pose, Double> {
        val c = candidates(corners, sizeMm, k, d)
        if (camUp == null || c.size == 1) return c[0]
        val best = c[0].second
        val eligible = c.filter { it.second <= maxOf(2.0 * best, best + 1.0) }
        return eligible.maxBy { dot(it.first.rotate(upInMarker), camUp) }
    }

    /**
     * Robot pozu: görünen bütün robot marker'larının köşeleri tek bir katı cisim olarak birlikte
     * çözülür. Başlangıç, görüntüde en büyük marker'ın IPPE çözümüdür; birden fazla marker varsa
     * iki IPPE çözümünün her biri bütün köşelerle iyileştirilir ve hatası küçük olan alınır.
     */
    fun solveRobot(
        markers: Map<Int, FloatArray>, robotMarkers: Map<Int, Pose>, k: Mat, d: MatOfDouble, camUp: DoubleArray?,
    ): RobotMeasurement? {
        val faces = markers.filterKeys { it in robotMarkers }
        if (faces.isEmpty()) return null
        val size = cfg.robotMarkerMm
        val objPts = faces.keys.flatMap { id -> markerCorners3d(size).map { robotMarkers.getValue(id).apply(it) } }
        val imgPts = faces.values.toList()
        val (largestId, largestCorners) = faces.entries.maxBy { polygonArea(it.value) }
        val robotFromMarker = robotMarkers.getValue(largestId)
        val markerFromRobot = robotFromMarker.inverse()

        val obj = toObj(objPts)
        val img = toImg(imgPts.reduce { a, b -> a + b })
        try {
            val camFromRobot = if (faces.size == 1) {
                // Robotun "yukarısı" bu marker'ın çerçevesinde:
                val upInMarker = robotFromMarker.inverse().rotate(doubleArrayOf(0.0, 0.0, 1.0))
                solveMarker(largestCorners, size, k, d, camUp, upInMarker).first * markerFromRobot
            } else {
                var best: Pair<Pose, Double>? = null
                for ((camFromMarker, _) in candidates(largestCorners, size, k, d)) {
                    val (rv, tv) = toRvecTvec(camFromMarker * markerFromRobot)
                    try {
                        Calib3d.solvePnP(obj, img, k, d, rv, tv, true, Calib3d.SOLVEPNP_ITERATIVE)
                        val p = toPose(rv, tv)
                        val e = reprojectionRms(obj, img, p, k, d)
                        if (best == null || e < best.second) best = p to e
                    } finally {
                        rv.release(); tv.release()
                    }
                }
                best!!.first
            }
            return RobotMeasurement(camFromRobot, reprojectionRms(obj, img, camFromRobot, k, d), faces.keys.sorted())
        } finally {
            obj.release(); img.release()
        }
    }

    private fun reprojectionRms(obj: MatOfPoint3f, img: MatOfPoint2f, camFromObj: Pose, k: Mat, d: MatOfDouble): Double {
        val (rv, tv) = toRvecTvec(camFromObj)
        val proj = MatOfPoint2f()
        try {
            Calib3d.projectPoints(obj, rv, tv, k, d, proj)
            val a = proj.toArray()
            val b = img.toArray()
            var s = 0.0
            for (i in a.indices) {
                val dx = a[i].x - b[i].x
                val dy = a[i].y - b[i].y
                s += dx * dx + dy * dy
            }
            return sqrt(s / a.size)
        } finally {
            rv.release(); tv.release(); proj.release()
        }
    }

    companion object {
        fun toObj(points: List<DoubleArray>) = MatOfPoint3f(*points.map { Point3(it[0], it[1], it[2]) }.toTypedArray())

        fun toImg(c: FloatArray) = MatOfPoint2f(*Array(c.size / 2) { Point(c[2 * it].toDouble(), c[2 * it + 1].toDouble()) })

        fun toPose(rvec: Mat, tvec: Mat): Pose {
            val r = Mat()
            try {
                Calib3d.Rodrigues(rvec, r)
                val rr = DoubleArray(9)
                r.get(0, 0, rr)
                val t = DoubleArray(3) { tvec.get(it, 0)[0] }
                return Pose(rr, t)
            } finally {
                r.release()
            }
        }

        fun toRvecTvec(p: Pose): Pair<Mat, Mat> {
            val r = Mat(3, 3, CvType.CV_64F).apply { put(0, 0, *p.r) }
            val rv = Mat()
            Calib3d.Rodrigues(r, rv)
            r.release()
            val tv = Mat(3, 1, CvType.CV_64F).apply { put(0, 0, *p.t) }
            return rv to tv
        }

        /** Dörtgenin alanı (piksel²). */
        fun polygonArea(c: FloatArray): Double {
            var s = 0.0
            val n = c.size / 2
            for (i in 0 until n) {
                val j = (i + 1) % n
                s += c[2 * i].toDouble() * c[2 * j + 1] - c[2 * j].toDouble() * c[2 * i + 1]
            }
            return abs(s) / 2
        }
    }
}
