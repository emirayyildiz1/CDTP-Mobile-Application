package com.cdtp_project.first.vision.logic

import com.cdtp_project.first.vision.Face
import com.cdtp_project.first.vision.RobotMarker
import com.cdtp_project.first.vision.RobotMarkerUse
import com.cdtp_project.first.vision.VisionConfig
import com.cdtp_project.first.vision.geom.Pose
import com.cdtp_project.first.vision.geom.averagePoses
import com.cdtp_project.first.vision.geom.cross
import com.cdtp_project.first.vision.geom.norm
import kotlin.math.asin

/*
 * Marker geometrisi, saha referansı ve kurulum kontrolü (prototipteki config.py ve
 * measurement.py'nin ilk bölümü). OpenCV kullanmaz.
 */

/** Yüzdeki marker'ın robot çerçevesindeki pozu (T_robot_marker). */
fun markerPoseInRobot(m: RobotMarker): Pose {
    // normal: yüzün dışa bakan yönü (= marker z), up: marker resminin "yukarısı" (= marker y).
    // Yan yüzlerde robotun üstü, üst yüzde robotun önü yukarıdadır.
    val (normal, up) = when (m.face) {
        Face.FRONT -> doubleArrayOf(1.0, 0.0, 0.0) to doubleArrayOf(0.0, 0.0, 1.0)
        Face.RIGHT -> doubleArrayOf(0.0, -1.0, 0.0) to doubleArrayOf(0.0, 0.0, 1.0)
        Face.BACK -> doubleArrayOf(-1.0, 0.0, 0.0) to doubleArrayOf(0.0, 0.0, 1.0)
        Face.LEFT -> doubleArrayOf(0.0, 1.0, 0.0) to doubleArrayOf(0.0, 0.0, 1.0)
        Face.TOP -> doubleArrayOf(0.0, 0.0, 1.0) to doubleArrayOf(1.0, 0.0, 0.0)
    }
    return Pose.fromColumns(cross(up, normal), up, normal, m.centerMm)
}

/** Seçilen kullanıma göre etkin robot marker'ları: {id: T_robot_marker}. */
fun activeRobotMarkers(cfg: VisionConfig, use: RobotMarkerUse = cfg.robotMarkerUse): Map<Int, Pose> =
    cfg.robotMarkers
        .filter {
            when (use) {
                RobotMarkerUse.BOTH -> true
                RobotMarkerUse.TOP_ONLY -> it.face == Face.TOP
                RobotMarkerUse.SIDE_ONLY -> it.face != Face.TOP
            }
        }
        .associate { it.id to markerPoseInRobot(it) }

/** Saha referansı: kameranın sahaya göre pozu ve hangi marker'dan kaç karede bulunduğu. */
data class FieldReference(val camFromField: Pose, val markerId: Int, val framesUsed: Int) {
    val fieldFromCam: Pose = camFromField.inverse()
}

/**
 * Referans penceresindeki istasyon marker pozlarından saha çerçevesini bulur. İstasyon levhası
 * görülmüşse o, görülmemişse yedek zemin marker'ı kullanılır. Saha çerçevesi marker çerçevesiyle
 * aynıdır (marker'ın istasyona göre yeri istasyon gelince ölçülecek).
 */
fun fieldReference(samples: List<Pair<Int, Pose>>, cfg: VisionConfig): FieldReference? {
    for (id in listOf(cfg.stationMarkerId, cfg.stationBackupMarkerId)) {
        val poses = samples.filter { it.first == id }.map { it.second }
        if (poses.isNotEmpty()) {
            val (avg, n) = averagePoses(poses, cfg.referenceOutlierDeg)
            return FieldReference(avg, id, n)
        }
    }
    return null
}

/** Telefonun sahaya göre yeri. */
data class CameraPlacement(val heightCm: Double, val tiltDownDeg: Double, val distanceToStationCm: Double)

fun cameraPlacement(ref: FieldReference): CameraPlacement {
    val fc = ref.fieldFromCam
    val opticalAxis = fc.axis(2)
    return CameraPlacement(
        heightCm = fc.t[2] / 10.0,
        tiltDownDeg = Math.toDegrees(asin((-opticalAxis[2]).coerceIn(-1.0, 1.0))),
        distanceToStationCm = norm(fc.t) / 10.0,
    )
}

/** Kurulum kontrolü sonucu. [errors] boş değilse test başlatılamaz (rapor 2.2). */
data class SetupCheck(
    val errors: List<String>,
    val warnings: List<String>,
    val stationFraction: Double,
    val robotFraction: Double,
    val camera: CameraPlacement?,
    val reference: FieldReference?,
) {
    val ok get() = errors.isEmpty()
}

/** Bir karenin kurulum penceresindeki özeti. */
data class WindowFrame(val atMs: Long, val station: List<Pair<Int, Pose>>, val robotVisible: Boolean)

fun setupCheck(window: List<WindowFrame>, cfg: VisionConfig): SetupCheck {
    val n = maxOf(window.size, 1)
    val stationFraction = window.count { it.station.isNotEmpty() }.toDouble() / n
    val robotFraction = window.count { it.robotVisible }.toDouble() / n
    val reference = fieldReference(window.flatMap { it.station }, cfg)
    val pct = { f: Double -> "%${"%.0f".format(100 * f)}" }
    val need = pct(cfg.minVisibleFraction)
    val sec = cfg.referenceWindowMs / 1000.0

    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    if (reference == null || stationFraction < cfg.minVisibleFraction) {
        errors += "İstasyon marker'ı (ID ${cfg.stationMarkerId}) yeterince görünmüyor: son ${"%.0f".format(sec)} s'de " +
            "görülme oranı ${pct(stationFraction)}, en az $need gerekli."
    }
    if (robotFraction < cfg.minVisibleFraction) {
        errors += "Robot marker'ı yeterince görünmüyor: son ${"%.0f".format(sec)} s'de görülme oranı " +
            "${pct(robotFraction)}, en az $need gerekli."
    }
    val camera = reference?.let(::cameraPlacement)
    if (camera != null) {
        val t = cfg.cameraTiltDegRange
        if (camera.tiltDownDeg !in t) {
            warnings += "Telefonun aşağı bakış açısı ${"%.0f".format(camera.tiltDownDeg)}°; önerilen " +
                "${"%.0f".format(t.start)}–${"%.0f".format(t.endInclusive)}°."
        }
        val h = cfg.cameraHeightCmRange
        if (camera.heightCm !in h) {
            warnings += "Telefonun yerden yüksekliği ${"%.0f".format(camera.heightCm)} cm; önerilen " +
                "${"%.0f".format(h.start)}–${"%.0f".format(h.endInclusive)} cm."
        }
    }
    return SetupCheck(errors, warnings, stationFraction, robotFraction, camera, reference)
}
