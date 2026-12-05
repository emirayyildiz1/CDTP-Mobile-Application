package com.cdtp_project.first.vision.cv

import com.cdtp_project.first.vision.VisionConfig
import org.opencv.calib3d.Calib3d
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.core.Size
import org.opencv.objdetect.CharucoBoard
import org.opencv.objdetect.CharucoDetector
import org.opencv.objdetect.Objdetect
import kotlin.math.hypot

/** Bir ayarlama görüntüsü: tahta köşelerinin 3B (mm) ve 2B (piksel) karşılıkları. */
class CalibrationView(val obj: List<Point3>, val img: List<Point>) {
    val centerX get() = img.sumOf { it.x } / img.size
    val centerY get() = img.sumOf { it.y } / img.size
    val spread get() = img.maxOf { it.x } - img.minOf { it.x }
}

/**
 * Kamera ayarlaması (rapor 1.4; prototipteki calibration.py): ChArUco tahtası görüntülerinden
 * kamera matrisi ve bozulma katsayıları. Tahta, bilgisayardaki make_charuco_board.py ile basılan
 * tahtadır (DICT_5X5_100, 8x6 kare, 28 mm kare, 21 mm marker).
 */
class CharucoCalibrator(private val cfg: VisionConfig) {
    private val board = CharucoBoard(
        Size(cfg.boardSquaresX.toDouble(), cfg.boardSquaresY.toDouble()),
        cfg.boardSquareMm.toFloat(), cfg.boardMarkerMm.toFloat(),
        Objdetect.getPredefinedDictionary(dictionaryId(cfg.boardDictionary)),
    )
    private val detector = CharucoDetector(board)
    private val boardCorners: List<Point3> = board.chessboardCorners.toList()

    val views = ArrayList<CalibrationView>()

    /** Tahta köşelerini bulur; yeterli köşe yoksa `null`. */
    fun detect(gray: Mat): CalibrationView? {
        val corners = Mat()
        val ids = Mat()
        try {
            detector.detectBoard(gray, corners, ids)
            if (ids.rows() < cfg.boardMinCorners) return null
            val obj = ArrayList<Point3>()
            val img = ArrayList<Point>()
            val c = FloatArray(2)
            for (i in 0 until ids.rows()) {
                val id = ids.get(i, 0)[0].toInt()
                corners.get(i, 0, c)
                obj += boardCorners[id]
                img += Point(c[0].toDouble(), c[1].toDouble())
            }
            return CalibrationView(obj, img)
        } finally {
            corners.release(); ids.release()
        }
    }

    /**
     * Görüntü öncekilerden yeterince farklıysa ekler (aynı yerden çok görüntü ayarlamayı
     * bozmasın diye). Dönen değer: eklendi mi.
     */
    fun offer(view: CalibrationView, imageWidth: Int): Boolean {
        val minMove = 0.06 * imageWidth
        val similar = views.any {
            hypot(it.centerX - view.centerX, it.centerY - view.centerY) < minMove &&
                kotlin.math.abs(it.spread - view.spread) < 0.1 * it.spread
        }
        if (similar) return false
        views += view
        return true
    }

    /** Ayarlamayı hesaplar. */
    fun calibrate(width: Int, height: Int): CameraIntrinsics {
        val objs = views.map { MatOfPoint3f(*it.obj.toTypedArray()) as Mat }
        val imgs = views.map { MatOfPoint2f(*it.img.toTypedArray()) as Mat }
        val k = Mat()
        val d = Mat()
        val rvecs = ArrayList<Mat>()
        val tvecs = ArrayList<Mat>()
        try {
            val rms = Calib3d.calibrateCamera(objs, imgs, Size(width.toDouble(), height.toDouble()), k, d, rvecs, tvecs)
            val kk = DoubleArray(9).also { k.get(0, 0, it) }
            val dd = DoubleArray(d.total().toInt()).also { d.get(0, 0, it) }
            return CameraIntrinsics(
                width = width, height = height,
                fx = kk[0], fy = kk[4], cx = kk[2], cy = kk[5],
                dist = dd, rmsPx = rms, views = views.size, source = "telefonda ChArUco ayarlaması",
            )
        } finally {
            (objs + imgs + rvecs + tvecs).forEach { it.release() }
            k.release(); d.release()
        }
    }
}
