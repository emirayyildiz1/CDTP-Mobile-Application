package com.cdtp_project.first.vision.geom

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Poz yardımcıları (bilgisayardaki prototipin geometry.py dosyasının karşılığı). OpenCV kullanmaz,
 * birim testlerinde JVM'de çalışır.
 *
 * İsimlendirme: T_a_b, b çerçevesindeki bir noktayı a çerçevesine taşır (p_a = T_a_b · p_b).
 * Uzunluklar milimetredir.
 */

/** Katı cisim dönüşümü: [r] satır sıralı 3x3 dönüş matrisi, [t] öteleme (mm). */
class Pose(val r: DoubleArray, val t: DoubleArray) {
    init {
        require(r.size == 9 && t.size == 3)
    }

    operator fun times(o: Pose): Pose {
        val rr = DoubleArray(9)
        for (i in 0..2) for (j in 0..2) {
            rr[3 * i + j] = r[3 * i] * o.r[j] + r[3 * i + 1] * o.r[3 + j] + r[3 * i + 2] * o.r[6 + j]
        }
        return Pose(rr, apply(o.t))
    }

    /** Noktayı dönüştürür. */
    fun apply(p: DoubleArray): DoubleArray = DoubleArray(3) { i ->
        r[3 * i] * p[0] + r[3 * i + 1] * p[1] + r[3 * i + 2] * p[2] + t[i]
    }

    /** Yalnız dönüş (vektör için). */
    fun rotate(v: DoubleArray): DoubleArray = DoubleArray(3) { i ->
        r[3 * i] * v[0] + r[3 * i + 1] * v[1] + r[3 * i + 2] * v[2]
    }

    fun inverse(): Pose {
        val rt = transpose(r)
        val ti = DoubleArray(3) { i -> -(rt[3 * i] * t[0] + rt[3 * i + 1] * t[1] + rt[3 * i + 2] * t[2]) }
        return Pose(rt, ti)
    }

    /** i. sütun (çerçevenin i. ekseninin üst çerçevedeki yönü). */
    fun axis(i: Int) = doubleArrayOf(r[i], r[3 + i], r[6 + i])

    companion object {
        val IDENTITY = Pose(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0), DoubleArray(3))

        fun fromColumns(x: DoubleArray, y: DoubleArray, z: DoubleArray, t: DoubleArray) =
            Pose(doubleArrayOf(x[0], y[0], z[0], x[1], y[1], z[1], x[2], y[2], z[2]), t.copyOf())
    }
}

fun transpose(m: DoubleArray) = DoubleArray(9) { k -> m[3 * (k % 3) + k / 3] }

fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

fun cross(a: DoubleArray, b: DoubleArray) =
    doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

fun norm(a: DoubleArray) = sqrt(dot(a, a))

fun rotZ(deg: Double): Pose {
    val a = Math.toRadians(deg)
    val c = cos(a)
    val s = sin(a)
    return Pose(doubleArrayOf(c, -s, 0.0, s, c, 0.0, 0.0, 0.0, 1.0), DoubleArray(3))
}

/** İki dönüş matrisi arasındaki açı (derece). */
fun rotationAngleDeg(a: DoubleArray, b: DoubleArray): Double {
    // trace(Aᵀ·B) = Σ a_ij b_ij
    var tr = 0.0
    for (k in 0..8) tr += a[k] * b[k]
    return Math.toDegrees(acos(((tr - 1.0) / 2.0).coerceIn(-1.0, 1.0)))
}

/**
 * Marker köşeleri, marker çerçevesinde (merkez orijin, x sağ, y yukarı, z dışarı).
 * Sıra OpenCV ArUco ile aynı: sol üst, sağ üst, sağ alt, sol alt (SOLVEPNP_IPPE_SQUARE bunu bekler).
 */
fun markerCorners3d(sizeMm: Double): List<DoubleArray> {
    val h = sizeMm / 2.0
    return listOf(
        doubleArrayOf(-h, h, 0.0), doubleArrayOf(h, h, 0.0),
        doubleArrayOf(h, -h, 0.0), doubleArrayOf(-h, -h, 0.0),
    )
}

/** Bir çerçevenin x ekseninin zemin (xy) düzlemindeki yönü, derece, (-180, 180]. */
fun headingDeg(r: DoubleArray): Double = Math.toDegrees(atan2(r[3], r[0]))

/** Açıyı (-180, 180] aralığına getirir. */
fun wrapDeg(angle: Double): Double {
    var a = (angle + 180.0) % 360.0
    if (a < 0) a += 360.0
    a -= 180.0
    return if (a == -180.0) 180.0 else a
}

/**
 * Dönüş matrislerinin ortalaması: toplamın en yakın dönüş matrisine izdüşümü (SVD yerine
 * kutupsal ayrışım, Newton yinelemesiyle; matrisler birbirine yakın olduğu için hızla yakınsar).
 */
fun averageRotations(rotations: List<DoubleArray>): DoubleArray {
    var m = DoubleArray(9)
    for (r in rotations) for (k in 0..8) m[k] += r[k] / rotations.size
    repeat(30) {
        val inv = invert3(m) ?: return rotations.first()
        val invT = transpose(inv)
        val next = DoubleArray(9) { k -> 0.5 * (m[k] + invT[k]) }
        var diff = 0.0
        for (k in 0..8) diff += abs(next[k] - m[k])
        m = next
        if (diff < 1e-12) return m
    }
    return m
}

fun invert3(m: DoubleArray): DoubleArray? {
    val det = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])
    if (abs(det) < 1e-12) return null
    val c = doubleArrayOf(
        m[4] * m[8] - m[5] * m[7], -(m[1] * m[8] - m[2] * m[7]), m[1] * m[5] - m[2] * m[4],
        -(m[3] * m[8] - m[5] * m[6]), m[0] * m[8] - m[2] * m[6], -(m[0] * m[5] - m[2] * m[3]),
        m[3] * m[7] - m[4] * m[6], -(m[0] * m[7] - m[1] * m[6]), m[0] * m[4] - m[1] * m[3],
    )
    return DoubleArray(9) { c[it] / det }
}

/**
 * Sabit bir nesnenin birçok karedeki pozunu ortalar. Önce diğerlerine en yakın poz (medoid)
 * bulunur; ondan [outlierDeg]'den fazla sapan pozlar (ör. IPPE'nin ters çözümü) atılır.
 * Dönen değer: (ortalama poz, kullanılan poz sayısı).
 */
fun averagePoses(poses: List<Pose>, outlierDeg: Double): Pair<Pose, Int> {
    require(poses.isNotEmpty())
    // Çok kare varsa medoid için seyrek örnek yeterli (O(n²) maliyeti sınırlamak için).
    val step = maxOf(1, poses.size / 60)
    val sample = poses.filterIndexed { i, _ -> i % step == 0 }
    val medoid = sample.minBy { p -> sample.sumOf { rotationAngleDeg(p.r, it.r) } }
    val kept = poses.filter { rotationAngleDeg(it.r, medoid.r) <= outlierDeg }
    val r = averageRotations(kept.map { it.r })
    val t = DoubleArray(3) { i -> kept.sumOf { it.t[i] } / kept.size }
    return Pose(r, t) to kept.size
}

/** Derece cinsinden açıların dairesel ortalaması. */
fun circularMeanDeg(angles: List<Double>): Double {
    val s = angles.sumOf { sin(Math.toRadians(it)) }
    val c = angles.sumOf { cos(Math.toRadians(it)) }
    return Math.toDegrees(atan2(s, c))
}

fun median(values: List<Double>): Double {
    val s = values.sorted()
    val n = s.size
    return if (n % 2 == 1) s[n / 2] else 0.5 * (s[n / 2 - 1] + s[n / 2])
}
