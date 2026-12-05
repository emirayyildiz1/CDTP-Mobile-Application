package com.cdtp_project.first.vision

import kotlinx.coroutines.flow.Flow

/** Saha koordinatında bir nokta (metre). Saha, istasyon marker'ına göre tanımlıdır. */
data class PointM(val x: Float, val y: Float)

/**
 * Görüntü işleme modülünün her işlenen karede verdiği ölçüm (prompt.txt bölüm 5.4).
 * Bilinmeyen değer `null`'dır; modül hiçbir değeri uydurmaz.
 *
 * İlk dokuz alan bölüm 5.4'teki taslaktır. Sonraki alanlar görüntü işleme raporundaki
 * ölçütler için eklendi; varsayılan değerleri olduğu için taslağa uyan kod değişmeden çalışır.
 */
data class VisionSample(
    /** Karenin çekildiği an (`SystemClock.elapsedRealtime` tabanında, ms). */
    val atElapsedMs: Long,
    val motion: MotionState?,
    /** Hareket ederken ileri/geri, dönerken sağ/sol; dururken `null`. */
    val direction: Direction?,
    /** Robot merkezinin istasyona göre zemindeki konumu. */
    val positionM: PointM?,
    /** Robotun ön yönü: saha x ekseninden saat yönünün tersine, (-180, 180]. */
    val headingDeg: Float?,
    /** Test başındaki konumdan düz (net) uzaklık. Test başlamadıysa `null`. */
    val distanceTravelledM: Float?,
    /** Robot yerleşme noktasında ve en az 1 s duruyor. */
    val docked: Boolean?,
    /** İlaç kutusu robotun 15 cm yakınında. Kutu hiç görülmediyse `null`. */
    val boxOnRobot: Boolean?,
    /** Bu karede robot marker'ı ölçüldü. */
    val markerVisible: Boolean,

    // --- Ek alanlar (görüntü işleme raporu) ---
    /** Konum bu karede ölçülmedi, son konum ve hızdan tahmin edildi (en çok 1 s; rapor 2.3). */
    val predicted: Boolean = false,
    /** Robot 1 s'den uzun süredir görünmüyor: "görüş kaybı" uyarısı (rapor 2.3). */
    val visionLost: Boolean = false,
    /** Test başından bu yana yön değişimi, sola (saat yönünün tersi) pozitif, derece. */
    val headingChangeDeg: Float? = null,
    /** Test başındaki yöne göre ilerleme: ileri pozitif, geri negatif (metre). */
    val progressM: Float? = null,
    /** İlaç kutusu ile robot arası zemindeki uzaklık (metre). */
    val boxDistanceM: Float? = null,
)

/** Görüntü işleme kaynağı. Uygulamanın geri kalanı kameranın nasıl işlendiğini bilmez. */
interface VisionSource {
    val samples: Flow<VisionSample>
}
