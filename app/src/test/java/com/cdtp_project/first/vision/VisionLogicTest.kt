package com.cdtp_project.first.vision

import com.cdtp_project.first.vision.geom.Pose
import com.cdtp_project.first.vision.geom.averagePoses
import com.cdtp_project.first.vision.geom.headingDeg
import com.cdtp_project.first.vision.geom.rotZ
import com.cdtp_project.first.vision.geom.rotationAngleDeg
import com.cdtp_project.first.vision.geom.wrapDeg
import com.cdtp_project.first.vision.logic.FrameObservation
import com.cdtp_project.first.vision.logic.MeasurementOutcome
import com.cdtp_project.first.vision.logic.MotionClassifier
import com.cdtp_project.first.vision.logic.RobotMeasurement
import com.cdtp_project.first.vision.logic.RobotTracker
import com.cdtp_project.first.vision.logic.VisionEngine
import com.cdtp_project.first.vision.logic.activeRobotMarkers
import com.cdtp_project.first.vision.logic.cameraPlacement
import com.cdtp_project.first.vision.logic.markerPoseInRobot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** Görüntü işleme mantık katmanı (OpenCV'siz) birim testleri. */
class VisionLogicTest {
    private val cfg = VisionConfig()

    // --- Geometri ----------------------------------------------------------------------------

    @Test
    fun pose_tersiIleCarpimBirimdir() {
        val p = rotZ(37.0) * Pose(Pose.IDENTITY.r, doubleArrayOf(10.0, -20.0, 5.0))
        val i = p * p.inverse()
        for (k in 0..8) assertEquals(Pose.IDENTITY.r[k], i.r[k], 1e-9)
        for (k in 0..2) assertEquals(0.0, i.t[k], 1e-9)
    }

    @Test
    fun wrapDeg_aralik() {
        assertEquals(180.0, wrapDeg(-180.0), 1e-9)
        assertEquals(-170.0, wrapDeg(190.0), 1e-9)
        assertEquals(10.0, wrapDeg(370.0), 1e-9)
    }

    @Test
    fun averagePoses_tersCozumuAtar() {
        val good = (0 until 9).map { rotZ(30.0 + it * 0.1) }
        val flipped = rotZ(30.0) * Pose(doubleArrayOf(1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, -1.0), DoubleArray(3))
        val (avg, n) = averagePoses(good + flipped, 10.0)
        assertEquals(9, n)
        assertEquals(30.4, headingDeg(avg.r), 0.05)
    }

    @Test
    fun ustMarker_ustKenariRobotunOnune() {
        val top = markerPoseInRobot(RobotMarker(4, Face.TOP, doubleArrayOf(0.0, 0.0, 340.0)))
        // marker y ekseni (resmin yukarısı) robotun önü (+x), z ekseni yukarı
        assertEquals(1.0, top.axis(1)[0], 1e-9)
        assertEquals(1.0, top.axis(2)[2], 1e-9)
        val side = markerPoseInRobot(RobotMarker(1, Face.RIGHT, doubleArrayOf(0.0, -57.5, 250.0)))
        assertEquals(-1.0, side.axis(2)[1], 1e-9) // sağ yüz -y'ye bakar
        assertEquals(1.0, side.axis(1)[2], 1e-9) // resmin yukarısı robotun üstü
    }

    @Test
    fun markerSecimi_yanUstIkisi() {
        assertEquals(setOf(1), activeRobotMarkers(cfg, RobotMarkerUse.SIDE_ONLY).keys)
        assertEquals(setOf(4), activeRobotMarkers(cfg, RobotMarkerUse.TOP_ONLY).keys)
        assertEquals(setOf(1, 4), activeRobotMarkers(cfg, RobotMarkerUse.BOTH).keys)
    }

    // --- Sahne: kamera, istasyon ve robot ----------------------------------------------------

    /** Kamera: istasyonun 140 cm önünde, 85 cm yukarıda, istasyona doğru aşağı bakıyor. */
    private val camFromField: Pose = run {
        val camPos = doubleArrayOf(0.0, -1400.0, 850.0)
        val z = doubleArrayOf(0.0, 1400.0, -850.0).let { v -> val n = kotlin.math.sqrt(v[1] * v[1] + v[2] * v[2]); doubleArrayOf(0.0, v[1] / n, v[2] / n) }
        val x = doubleArrayOf(1.0, 0.0, 0.0)
        val y = doubleArrayOf(z[1] * x[2] - z[2] * x[1], z[2] * x[0] - z[0] * x[2], z[0] * x[1] - z[1] * x[0])
        Pose.fromColumns(x, y, z, camPos).inverse()
    }

    private fun robotAt(xCm: Double, yCm: Double, headingDeg: Double): Pose =
        camFromField * (rotZ(headingDeg).let { Pose(it.r, doubleArrayOf(xCm * 10, yCm * 10, 0.0)) })

    private fun obs(atMs: Long, robot: Pose?, box: Pose? = null) = FrameObservation(
        atMs = atMs,
        visibleIds = setOfNotNull(10, if (robot != null) 1 else null),
        robot = robot?.let { RobotMeasurement(it, 0.5, listOf(1)) },
        station = listOf(10 to camFromField),
        camFromBox = box,
    )

    @Test
    fun telefonYerlesimi() {
        val engine = VisionEngine(cfg)
        for (i in 0..70) engine.process(obs(i * 33L, robotAt(-60.0, 15.0, 0.0)))
        val c = cameraPlacement(engine.setup!!.reference!!)
        assertEquals(85.0, c.heightCm, 0.1)
        assertEquals(31.3, c.tiltDownDeg, 0.1)
    }

    @Test
    fun kurulum_istasyonYoksaTestBaslamaz() {
        val engine = VisionEngine(cfg)
        for (i in 0..70) engine.process(FrameObservation(i * 33L, setOf(1), RobotMeasurement(robotAt(0.0, 0.0, 0.0), 0.5, listOf(1)), emptyList(), null))
        val check = engine.start()
        assertFalse(check.ok)
        assertFalse(engine.running)
    }

    @Test
    fun kurulum_robotYoksaTestBaslamaz() {
        val engine = VisionEngine(cfg)
        for (i in 0..70) engine.process(obs(i * 33L, null))
        assertFalse(engine.start().ok)
    }

    /** Robotu 0'dan 120 cm'ye 30 cm/s ile ileri sürer; sonra durur. */
    private fun driveForward(engine: VisionEngine, fromMs: Long, speedCmS: Double, distCm: Double, startX: Double, headingDeg: Double = 0.0): Long {
        var t = fromMs
        val h = Math.toRadians(headingDeg)
        val dur = (distCm / speedCmS * 1000).toLong()
        var k = 0L
        while (k <= dur) {
            val d = speedCmS * k / 1000.0
            engine.process(obs(t, robotAt(startX + d * cos(h), 15.0 + d * sin(h), headingDeg)))
            t += 33; k += 33
        }
        return t
    }

    @Test
    fun mesafe_yon_ve_hareketSinifi() {
        val engine = VisionEngine(cfg)
        var t = 0L
        repeat(70) { engine.process(obs(t, robotAt(-60.0, 15.0, 0.0))); t += 33 }
        assertTrue(engine.start(t).ok)
        repeat(30) { engine.process(obs(t, robotAt(-60.0, 15.0, 0.0))); t += 33 }
        t = driveForward(engine, t, 30.0, 120.0, -60.0)
        var last = engine.process(obs(t, robotAt(60.0, 15.0, 0.0)))
        repeat(60) { t += 33; last = engine.process(obs(t, robotAt(60.0, 15.0, 0.0))) }
        assertEquals(1.20, last.sample.distanceTravelledM!!.toDouble(), 0.01)
        assertEquals(1.20, last.sample.progressM!!.toDouble(), 0.01)
        assertEquals(MotionState.STATIC, last.sample.motion)
        val summary = engine.stop()!!
        val forward = summary.motionSegments.filter { it.motion == MotionState.MOVING && it.direction == Direction.FORWARD }
        assertEquals(1, forward.size)
        assertEquals(4000.0, (forward[0].endMs - forward[0].startMs).toDouble(), 600.0)
        assertEquals(120.0, summary.netDistanceCm!!, 1.0)
    }

    @Test
    fun geri_ve_donus() {
        val engine = VisionEngine(cfg)
        var t = 0L
        repeat(70) { engine.process(obs(t, robotAt(0.0, 15.0, 0.0))); t += 33 }
        engine.start(t)
        repeat(30) { engine.process(obs(t, robotAt(0.0, 15.0, 0.0))); t += 33 }
        // 90° sağa dön (saat yönü: açı azalır), 45°/s
        val seen = HashSet<Pair<MotionState?, Direction?>>()
        for (k in 0..60) {
            val r = engine.process(obs(t, robotAt(0.0, 15.0, -90.0 * k / 60)))
            seen += r.sample.motion to r.sample.direction
            t += 33
        }
        var r = engine.process(obs(t, robotAt(0.0, 15.0, -90.0)))
        repeat(40) { t += 33; r = engine.process(obs(t, robotAt(0.0, 15.0, -90.0))) }
        assertTrue(MotionState.TURNING to Direction.RIGHT in seen)
        assertEquals(-90.0, r.sample.headingChangeDeg!!.toDouble(), 2.0)
        // robot -90°'ye bakarken -y yönüne gitmek ileri, +y geri
        for (k in 0..60) { r = engine.process(obs(t, robotAt(0.0, 15.0 + 20.0 * k / 30, -90.0))); t += 33 }
        assertEquals(Direction.BACKWARD, r.sample.direction)
    }

    @Test
    fun kisaKesinti_tahmin_uzunKesinti_goruskaybi() {
        val tracker = RobotTracker(cfg)
        var t = 0L
        for (k in 0..60) { tracker.step(t, Triple(k * 1.0, 0.0, 0.0)); t += 33 } // 30 cm/s
        // 0,8 s görünmüyor: tahmin sürer ve konum ilerler
        var s = tracker.step(t, null)
        while (t < 61 * 33 + 800) { t += 33; s = tracker.step(t, null) }
        assertNotNull(s)
        assertFalse(s!!.measured)
        assertEquals(61.0 + 0.8 * 30.0, s.xCm, 3.0)
        // 1 s'yi aşınca iz kayıp
        while (t < 61 * 33 + 1100) { t += 33; s = tracker.step(t, null) }
        assertNull(s)
    }

    @Test
    fun sicramaAtlanir_artArdaGelirseIzYenidenBaslar() {
        val tracker = RobotTracker(cfg)
        var t = 0L
        repeat(30) { tracker.step(t, Triple(0.0, 0.0, 0.0)); t += 33 }
        tracker.step(t, Triple(40.0, 0.0, 0.0)); t += 33
        assertEquals(MeasurementOutcome.REJECTED_JUMP, tracker.lastOutcome)
        tracker.step(t, Triple(0.0, 0.0, 25.0 + 20.0)); t += 33 // yarım kapanma: yön 45° sapıyor
        assertEquals(MeasurementOutcome.REJECTED_JUMP, tracker.lastOutcome)
        var s = tracker.step(t, Triple(0.2, 0.0, 0.5)); t += 33
        assertEquals(MeasurementOutcome.ACCEPTED, tracker.lastOutcome)
        assertEquals(0.0, s!!.xCm, 1.0)
        repeat(cfg.jumpResetFrames) { s = tracker.step(t, Triple(50.0, 0.0, 0.0)); t += 33 }
        assertEquals(MeasurementOutcome.RESET, tracker.lastOutcome)
        assertEquals(50.0, s!!.xCm, 0.01)
    }

    @Test
    fun hareketSinifi_titremezBekler() {
        val m = MotionClassifier(cfg)
        val still = com.cdtp_project.first.vision.logic.TrackState(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, true, 0)
        val moving = still.copy(vxCmS = 10.0)
        assertEquals(MotionState.STATIC, m.step(0, still)!!.motion)
        assertEquals(MotionState.STATIC, m.step(100, moving)!!.motion) // henüz 300 ms dolmadı
        assertEquals(MotionState.MOVING, m.step(450, moving)!!.motion)
        assertEquals(Direction.FORWARD, m.step(500, moving)!!.direction)
    }

    @Test
    fun kutu_15cmKurali() {
        val engine = VisionEngine(cfg)
        var t = 0L
        // Kutu zeminde, istasyona göre x = -20 cm
        val box = camFromField * Pose(Pose.IDENTITY.r, doubleArrayOf(-200.0, 150.0, 0.0))
        repeat(70) { engine.process(obs(t, robotAt(-60.0, 15.0, 0.0), box)); t += 33 }
        engine.start(t)
        val events = ArrayList<Pair<Double, Boolean?>>()
        var x = -60.0
        while (x <= 60.0) {
            val r = engine.process(obs(t, robotAt(x, 15.0, 0.0), box))
            events += x to r.sample.boxOnRobot
            x += 0.5; t += 33 // 15 cm/s
        }
        // Robot kutudan 15 cm'den yakınken "yakın", uzaktayken "uzak"; geçişler ~0,5 s gecikmeli.
        val near = events.filter { it.second == true }.map { it.first }
        assertTrue(near.isNotEmpty())
        assertEquals(-20.0 - 15.0 + 7.5, near.first(), 3.0)
        assertEquals(-20.0 + 15.0 + 7.5, near.last(), 3.0)
        assertEquals(false, events.last().second)
    }

    @Test
    fun yerlesme_noktadaDurunca() {
        val engine = VisionEngine(cfg)
        engine.dockTarget = com.cdtp_project.first.vision.logic.DockTarget(30.0, 15.0, 0.0)
        var t = 0L
        repeat(70) { engine.process(obs(t, robotAt(0.0, 15.0, 0.0))); t += 33 }
        engine.start(t)
        t = driveForward(engine, t, 20.0, 30.0, 0.0)
        var docked: Boolean? = null
        var dockedAt = -1L
        repeat(90) {
            val r = engine.process(obs(t, robotAt(30.0, 15.0, 0.0)))
            if (r.sample.docked == true && dockedAt < 0) dockedAt = t
            docked = r.sample.docked; t += 33
        }
        assertEquals(true, docked)
        assertTrue(dockedAt > 0)
        // İstasyona ulaşmayan robot: yanlış "yerleşti" yok
        val e2 = VisionEngine(cfg).apply { dockTarget = com.cdtp_project.first.vision.logic.DockTarget(30.0, 15.0, 0.0) }
        t = 0L
        repeat(70) { e2.process(obs(t, robotAt(0.0, 15.0, 0.0))); t += 33 }
        e2.start(t)
        t = driveForward(e2, t, 20.0, 10.0, 0.0)
        repeat(90) { assertFalse(e2.process(obs(t, robotAt(10.0, 15.0, 0.0))).sample.docked == true); t += 33 }
    }

    @Test
    fun rotationAngle_simetrik() {
        assertEquals(30.0, rotationAngleDeg(rotZ(0.0).r, rotZ(30.0).r), 1e-6)
    }
}
