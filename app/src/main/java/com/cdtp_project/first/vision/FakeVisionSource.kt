package com.cdtp_project.first.vision

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Sahte test senaryoları (prompt.txt bölüm 5.3–5.4): kamera ve robot olmadan görev akışını,
 * değerlendirmeyi, kaydı ve raporu uçtan uca denemek için. Kamera testi ekranının geliştirici
 * araçlarından seçilir. Seçiliyken test kameradan ve robottan değil, buradan beslenir:
 * görüntü [FakeVisionSource]'tan, robot satırları `session.FakeTelemetryScript`'ten gelir
 * (satırlar gerçek ayrıştırıcıdan geçer).
 *
 * [expected]: senaryonun hangi görevde GEÇTİ vermesi beklendiği (yalnız bilgi; test bunu doğrular).
 */
enum class FakeScenario(val title: String, val expected: String) {
    STATIC("Hareketsiz dur (30 s)", "Statik denge: GEÇTİ"),
    RECOVERY("Hareketsiz dur, 10° itilip toparlanır", "Statik denge: GEÇTİ, toparlanma 1"),
    TIP_OVER("Hareketsiz dur, sonra devrilir", "Statik denge: KALDI (eğim)"),
    FORWARD_1M("1 m ileri git ve dur", "İleri git ve dur: GEÇTİ"),
    BACKWARD_1M("1 m geri git ve dur", "Geri git ve dur: GEÇTİ"),
    TURN_RIGHT_90("Sağa 90° dön", "Sağa dönüş: GEÇTİ"),
    TURN_LEFT_90("Sola 90° dön", "Sola dönüş: GEÇTİ"),
    BOX_DROP("1 m ileri, kutu düşüyor", "İleri git ve dur: KALDI (kutu)"),
    LINK_GAP("1 m ileri, bağlantı 4 s kopuyor + bozuk satır", "İleri git ve dur: GEÇTİ, raporda 1 kopma"),
    DOCK("İstasyona yerleş, şarj başlar", "Şarj etme: GEÇTİ"),
    DOCK_NO_CHARGE("İstasyona yerleş, şarj başlamaz", "Şarj etme: KALDI (şarj)"),
    INTEGRATED("Bütünleşik görev (tam)", "Bütünleşik görev: GEÇTİ"),
}

object FakeVisionSource {
    /** Test başından [t] ms sonraki örnek. [atElapsedMs]: örneğin zaman damgası. */
    fun sample(s: FakeScenario, t: Long, atElapsedMs: Long): VisionSample {
        val sec = t / 1000.0
        var x = 0.0; var y = 0.0; var heading = 0.0
        var motion = MotionState.STATIC; var dir: Direction? = null
        var box: Boolean? = true; var docked: Boolean? = false
        when (s) {
            FakeScenario.FORWARD_1M, FakeScenario.BACKWARD_1M, FakeScenario.BOX_DROP, FakeScenario.LINK_GAP -> {
                val sign = if (s == FakeScenario.BACKWARD_1M) -1.0 else 1.0
                x = sign * ramp(sec, 2.0, 6.0)
                if (sec in 2.0..6.0) { motion = MotionState.MOVING; dir = if (sign > 0) Direction.FORWARD else Direction.BACKWARD }
                if (s == FakeScenario.BOX_DROP && sec >= 4.0) box = false
            }
            FakeScenario.TURN_RIGHT_90, FakeScenario.TURN_LEFT_90 -> {
                val sign = if (s == FakeScenario.TURN_RIGHT_90) -1.0 else 1.0
                heading = sign * 90.0 * ramp(sec, 1.0, 3.0)
                if (sec in 1.0..3.0) { motion = MotionState.TURNING; dir = if (sign < 0) Direction.RIGHT else Direction.LEFT }
            }
            FakeScenario.STATIC, FakeScenario.RECOVERY, FakeScenario.TIP_OVER -> Unit
            FakeScenario.DOCK, FakeScenario.DOCK_NO_CHARGE -> {
                x = 0.3 * ramp(sec, 2.0, 5.0)
                if (sec in 2.0..5.0) { motion = MotionState.MOVING; dir = Direction.FORWARD }
                docked = sec >= DOCK_AT_S
            }
            FakeScenario.INTEGRATED -> {
                // 0–6 s dur → 6–10 s 1 m ileri → 10–12 s sola 90° → 12–18 s hedefte dur →
                // 18–21 s istasyona 0,3 m → 22 s'de yerleşir (şarj 23 s'de başlar).
                x = ramp(sec, 6.0, 10.0)
                heading = 90.0 * ramp(sec, 10.0, 12.0)
                val toDock = 0.3 * ramp(sec, 18.0, 21.0)
                x += toDock * cos(Math.toRadians(heading)); y += toDock * sin(Math.toRadians(heading))
                when {
                    sec in 6.0..10.0 || sec in 18.0..21.0 -> { motion = MotionState.MOVING; dir = Direction.FORWARD }
                    sec in 10.0..12.0 -> { motion = MotionState.TURNING; dir = Direction.LEFT }
                }
                docked = sec >= INTEGRATED_DOCK_AT_S
            }
        }
        return VisionSample(
            atElapsedMs = atElapsedMs, motion = motion, direction = dir,
            positionM = PointM(x.toFloat(), y.toFloat()), headingDeg = heading.toFloat(),
            distanceTravelledM = hypot(x, y).toFloat(), docked = docked, boxOnRobot = box, markerVisible = true,
            headingChangeDeg = heading.toFloat(), progressM = x.toFloat(), boxDistanceM = if (box == true) 0.05f else 0.4f,
        )
    }

    /** [a]–[b] saniye arasında 0'dan 1'e doğrusal. */
    private fun ramp(sec: Double, a: Double, b: Double) = ((sec - a) / (b - a)).coerceIn(0.0, 1.0)

    const val DOCK_AT_S = 6.0
    const val INTEGRATED_DOCK_AT_S = 22.0
}
