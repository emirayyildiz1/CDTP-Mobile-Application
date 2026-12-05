package com.cdtp_project.first.vision.camera

import android.content.Context
import com.cdtp_project.first.vision.cv.CameraIntrinsics
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Kamera ayarlamasının saklandığı yer (uygulamanın kendi klasöründe JSON).
 *
 * Ayarlama yoksa bilgisayardaki ayarlama ([FALLBACK]) kullanılır. O ayarlama Samsung kamera
 * uygulamasıyla çekilen 1080p videodan yapıldı; bu uygulamanın kamera akışı aynı görüş alanında
 * olmayabilir. Bu yüzden ekranda "doğrulanmadı" diye gösterilir ve telefonda ayarlama önerilir.
 */
class CalibrationStore(context: Context) {
    private val file = File(context.filesDir, "camera_calibration.json")

    fun load(): CameraIntrinsics? = runCatching {
        if (!file.exists()) return null
        val j = JSONObject(file.readText())
        val d = j.getJSONArray("dist")
        CameraIntrinsics(
            width = j.getInt("width"), height = j.getInt("height"),
            fx = j.getDouble("fx"), fy = j.getDouble("fy"), cx = j.getDouble("cx"), cy = j.getDouble("cy"),
            dist = DoubleArray(d.length()) { d.getDouble(it) },
            rmsPx = j.optDouble("rms_px").takeIf { !it.isNaN() },
            views = j.optInt("views", -1).takeIf { it >= 0 },
            source = j.optString("source"),
        )
    }.getOrNull()

    fun save(c: CameraIntrinsics) {
        val j = JSONObject()
            .put("width", c.width).put("height", c.height)
            .put("fx", c.fx).put("fy", c.fy).put("cx", c.cx).put("cy", c.cy)
            .put("dist", JSONArray(c.dist.toList()))
            .put("rms_px", c.rmsPx ?: JSONObject.NULL)
            .put("views", c.views ?: JSONObject.NULL)
            .put("source", c.source)
            .put("created_ms", System.currentTimeMillis())
        file.writeText(j.toString(1))
    }

    fun clear() {
        file.delete()
    }

    companion object {
        /** Bilgisayardaki config/camera.yaml (2026-12-01, calibration2_yatay.mp4, 60 görüntü, RMS 0,22 px). */
        val FALLBACK = CameraIntrinsics(
            width = 1920, height = 1080,
            fx = 1743.1599, fy = 1745.8304, cx = 969.7786, cy = 524.3347,
            dist = doubleArrayOf(0.020813, -0.01573, -0.004053, 0.003171, 0.12723),
            rmsPx = 0.2166, views = 60,
            source = "bilgisayar ayarlaması (kamera uygulaması videosu; bu uygulamada doğrulanmadı)",
        )
    }
}
