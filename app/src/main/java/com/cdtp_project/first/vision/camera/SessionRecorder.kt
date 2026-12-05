package com.cdtp_project.first.vision.camera

import com.cdtp_project.first.vision.cv.CameraIntrinsics
import com.cdtp_project.first.vision.logic.FrameResult
import com.cdtp_project.first.vision.logic.SessionSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.util.Locale

/**
 * Bir testin kare kare kaydı (frames.csv) ve özeti (summary.json). Ham marker köşeleri de yazılır;
 * böylece aynı test bilgisayardaki prototiple yeniden işlenip karşılaştırılabilir (rapor 4.1).
 */
class SessionRecorder(val dir: File) {
    private val out: BufferedWriter

    init {
        dir.mkdirs()
        out = File(dir, "frames.csv").bufferedWriter()
        out.write(
            "session_ms,frame_elapsed_ms,visible_ids,robot_ids,reproj_px,meas_x_cm,meas_y_cm,meas_heading_deg," +
                "outcome,x_cm,y_cm,heading_deg,predicted,vision_lost,motion,direction,distance_cm,progress_cm," +
                "heading_change_deg,box_x_cm,box_y_cm,box_distance_cm,box_on_robot,docked,latency_ms,corners\n",
        )
    }

    fun write(r: FrameResult, corners: Map<Int, FloatArray>, latencyMs: Long?) {
        val s = r.sample
        val f = { v: Double? -> v?.let { String.format(Locale.US, "%.2f", it) }.orEmpty() }
        val fl = { v: Float? -> v?.let { String.format(Locale.US, "%.2f", it.toDouble()) }.orEmpty() }
        val b = { v: Boolean? -> v?.let { if (it) "1" else "0" }.orEmpty() }
        val cornerText = corners.entries.joinToString(";") { (id, c) ->
            "$id:" + c.joinToString(" ") { String.format(Locale.US, "%.2f", it) }
        }
        val row = listOf(
            r.sessionMs?.toString().orEmpty(),
            s.atElapsedMs.toString(),
            corners.keys.sorted().joinToString(" "),
            r.robotMarkerIds.joinToString(" "),
            f(r.reprojPx),
            f(r.measuredField?.first), f(r.measuredField?.second), f(r.measuredField?.third),
            r.outcome.name,
            f(r.track?.xCm), f(r.track?.yCm), f(r.track?.headingDeg),
            b(s.predicted), b(s.visionLost),
            s.motion?.name.orEmpty(), s.direction?.name.orEmpty(),
            fl(s.distanceTravelledM?.times(100)), fl(s.progressM?.times(100)), fl(s.headingChangeDeg),
            f(r.boxFieldCm?.first), f(r.boxFieldCm?.second), fl(s.boxDistanceM?.times(100)),
            b(s.boxOnRobot), b(s.docked),
            latencyMs?.toString().orEmpty(),
            "\"$cornerText\"",
        )
        out.write(row.joinToString(","))
        out.write("\n")
    }

    fun finish(summary: SessionSummary?, intr: CameraIntrinsics, settings: JSONObject) {
        out.close()
        val j = JSONObject()
        j.put("settings", settings)
        j.put("camera", JSONObject()
            .put("width", intr.width).put("height", intr.height)
            .put("fx", intr.fx).put("fy", intr.fy).put("cx", intr.cx).put("cy", intr.cy)
            .put("dist", JSONArray(intr.dist.toList())).put("source", intr.source))
        if (summary != null) j.put("summary", summaryJson(summary))
        File(dir, "summary.json").writeText(j.toString(1))
    }

    companion object {
        fun summaryJson(s: SessionSummary): JSONObject {
            val tri = { t: Triple<Double, Double, Double>? ->
                t?.let { JSONObject().put("x_cm", it.first).put("y_cm", it.second).put("heading_deg", it.third) } ?: JSONObject.NULL
            }
            return JSONObject()
                .put("duration_ms", s.durationMs)
                .put("frames", s.frames)
                .put("robot_seen_frames", s.robotSeenFrames)
                .put("reliable_frames", s.reliableFrames)
                .put("predicted_frames", s.predictedFrames)
                .put("lost_frames", s.lostFrames)
                .put("rejected_jumps", s.rejectedJumps)
                .put("vision_lost_events", s.visionLostEvents)
                .put("longest_gap_ms", s.longestGapMs)
                .put("mean_fps", s.meanFps)
                .put("mean_latency_ms", s.meanLatencyMs ?: JSONObject.NULL)
                .put("max_latency_ms", s.maxLatencyMs ?: JSONObject.NULL)
                .put("start", tri(s.startCm))
                .put("end", tri(s.endCm))
                .put("net_distance_cm", s.netDistanceCm ?: JSONObject.NULL)
                .put("progress_cm", s.progressCm ?: JSONObject.NULL)
                .put("path_length_cm", s.pathLengthCm)
                .put("heading_change_deg", s.headingChangeDeg ?: JSONObject.NULL)
                .put("motion_segments", JSONArray(s.motionSegments.map {
                    JSONObject().put("start_ms", it.startMs).put("end_ms", it.endMs)
                        .put("motion", it.motion?.name ?: JSONObject.NULL).put("direction", it.direction?.name ?: JSONObject.NULL)
                }))
                .put("box_events", JSONArray(s.boxEvents.map { JSONObject().put("at_ms", it.atMs).put("on_robot", it.value) }))
                .put("dock_events", JSONArray(s.dockEvents.map { JSONObject().put("at_ms", it.atMs).put("docked", it.value) }))
                .put("reference_marker", s.reference.markerId)
                .put("reference_frames", s.reference.framesUsed)
                .put("camera_height_cm", s.setup.camera?.heightCm ?: JSONObject.NULL)
                .put("camera_tilt_deg", s.setup.camera?.tiltDownDeg ?: JSONObject.NULL)
                .put("camera_distance_cm", s.setup.camera?.distanceToStationCm ?: JSONObject.NULL)
                .put("setup_warnings", JSONArray(s.setup.warnings))
        }
    }
}
