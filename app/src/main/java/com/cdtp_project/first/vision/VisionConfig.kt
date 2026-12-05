package com.cdtp_project.first.vision

/**
 * Görüntü işleme modülünün bütün ayarları (Görüntü İşleme iş paketleri raporu; bilgisayardaki
 * prototipin config/markers.yaml ve config/pipeline.yaml dosyalarının karşılığı).
 * Uzunluklar mm, açılar derece, süreler ms. Değerler AppConfig.vision üzerinden okunur.
 */
data class VisionConfig(
    /** ArUco sözlüğü (OpenCV Objdetect.DICT_4X4_50). */
    val dictionary: String = "DICT_4X4_50",

    // --- Robot marker'ları -----------------------------------------------------------------
    /**
     * Robottaki marker'lar. Robot çerçevesi: orijin iki tekerin ortası, zemin hizası;
     * x robotun önü, y robotun solu, z yukarı. Şu an sahte robot (kutu, 34 cm yüksek,
     * 11,5 cm derin) ölçüleriyle dolu. ROBOT GELİNCE ÖLÇÜLÜP GÜNCELLENECEK.
     */
    val robotMarkers: List<RobotMarker> = listOf(
        RobotMarker(id = 1, face = Face.RIGHT, centerMm = doubleArrayOf(0.0, -57.5, 250.0)),
        RobotMarker(id = 4, face = Face.TOP, centerMm = doubleArrayOf(0.0, 0.0, 340.0)),
    ),
    /** Robot marker'larının siyah kenar dahil kenar uzunluğu. */
    val robotMarkerMm: Double = 56.0,
    /** Hangi robot marker'ları kullanılsın (yan / üst / ikisi). Kamera testi ekranından seçilir. */
    val robotMarkerUse: RobotMarkerUse = RobotMarkerUse.BOTH,

    // --- İstasyon ve kutu ------------------------------------------------------------------
    /** İstasyon marker'ı (yatay, yüzü yukarı). Saha koordinatları bu marker'a göredir. */
    val stationMarkerId: Int = 10,
    val stationMarkerMm: Double = 80.0,
    /** Yedek zemin marker'ı (istasyon marker'ı kullanılamazsa). */
    val stationBackupMarkerId: Int = 11,
    /** İlaç kutusu kapağındaki marker (yatay). */
    val boxMarkerId: Int = 20,
    val boxMarkerMm: Double = 40.0,

    // --- Algılama ve poz -----------------------------------------------------------------
    /** Köşe iyileştirme: NONE, SUBPIX, CONTOUR, APRILTAG (prototipte APRILTAG yansızdı). */
    val cornerRefinement: String = "APRILTAG",
    /**
     * OpenCV'nin hızlı ArUco3 araması: marker'lar küçültülmüş görüntüde aranır, köşeler tam
     * çözünürlükte iyileştirilir. Telefonda 1080p'de tam arama ~4 kare/s kaldığı için açık.
     */
    val useAruco3Detection: Boolean = true,
    /** Bundan büyük yeniden izdüşüm hatalı robot pozu güvenilmez sayılır (piksel). */
    val maxReprojectionErrorPx: Double = 3.0,
    /** Analiz görüntüsünün hedef çözünürlüğü (ayarlama da bu çözünürlükte yapılır). */
    val analysisWidth: Int = 1920,
    val analysisHeight: Int = 1080,

    // --- Referans ve kurulum kontrolü (rapor 2.2) ------------------------------------------
    /** Kurulum kontrolü ve istasyon referansı için bakılan son süre. */
    val referenceWindowMs: Long = 2_000,
    /** Bu pencerede istasyon ve robot en az bu oranda karede görünmeli. */
    val minVisibleFraction: Double = 0.5,
    /** Ortalamaya girmeyecek kadar farklı istasyon pozları (derece). */
    val referenceOutlierDeg: Double = 10.0,
    /** Önerilen telefon yerleşimi (yalnız uyarı). */
    val cameraTiltDegRange: ClosedFloatingPointRange<Double> = 20.0..40.0,
    val cameraHeightCmRange: ClosedFloatingPointRange<Double> = 50.0..100.0,

    // --- İz takibi ve kısa kesinti (rapor 2.3) ---------------------------------------------
    /** Bu süreye kadar marker görünmezse konum tahminle sürdürülür. */
    val maxPredictionMs: Long = 1_000,
    /** Tahminden bu kadar uzak ölçüm sıçrama sayılır ve atlanır (cm). */
    val jumpGateCm: Double = 15.0,
    /** Tahminden bu kadar farklı yön sıçrama sayılır (derece). */
    val jumpGateDeg: Double = 30.0,
    /** Art arda bu kadar sıçrama gelirse iz yeni konumdan yeniden başlar. */
    val jumpResetFrames: Int = 5,
    /** Kalman süreç gürültüsü: ivme (cm/s²) ve açısal ivme (°/s²) standart sapması. */
    val accelNoiseCmS2: Double = 60.0,
    val angularAccelNoiseDegS2: Double = 180.0,
    /** Ölçüm gürültüsü standart sapması. */
    val positionNoiseCm: Double = 0.7,
    val headingNoiseDeg: Double = 2.0,

    // --- Hareket durumu ve yön (rapor 3.1) -------------------------------------------------
    // Eşikler Kontrol ve Otomasyon ekibinin tasarım hızları gelince gözden geçirilecek.
    /** Bu hızın üstü hareket (cm/s); istasyona yavaş yanaşma da sayılacak kadar düşük. */
    val moveSpeedCmS: Double = 3.0,
    /** Bu açısal hızın üstü dönüş (°/s). */
    val turnRateDegS: Double = 15.0,
    /** Yeni durum ilan edilmeden önce bu kadar sürmeli (titremeyi önler; ölçüt ≤1 s). */
    val stateHoldMs: Long = 300,

    // --- Kutu (rapor 3.2) ------------------------------------------------------------------
    /** Kutu ile robot arası zemindeki uzaklık bunu aşarsa kutu robot üzerinde değil. */
    val boxOffRobotCm: Double = 15.0,
    /** Uzaklık bu süre boyunca eşiği aşarsa karar değişir. */
    val boxHoldMs: Long = 500,

    // --- Şarja yerleşme (rapor 3.3) --------------------------------------------------------
    /**
     * Robot yerleştiğinde robot merkezinin istasyona göre konumu (cm) ve yönü (derece).
     * İSTASYON GELİNCE ÖLÇÜLECEK. Kamera testi ekranında "Burayı yerleşme noktası yap" ile
     * o anki robot konumu atanabilir.
     */
    val dockXCm: Double = 0.0,
    val dockYCm: Double = 0.0,
    val dockHeadingDeg: Double = 0.0,
    val dockRadiusCm: Double = 5.0,
    val dockHeadingTolDeg: Double = 15.0,
    /** Robot bu süre sınırlar içinde durursa yerleşmiş sayılır. */
    val dockSettleMs: Long = 1_000,

    // --- Görev ölçümleri (rapor 3.4) -------------------------------------------------------
    /** Başlangıç konumu, test başladıktan sonraki bu sürenin ortancasıdır. */
    val startPoseWindowMs: Long = 500,

    // --- ChArUco ayarlama tahtası (rapor 1.4) ----------------------------------------------
    val boardDictionary: String = "DICT_5X5_100",
    val boardSquaresX: Int = 8,
    val boardSquaresY: Int = 6,
    val boardSquareMm: Double = 28.0,
    val boardMarkerMm: Double = 21.0,
    /** Bir görüntünün kullanılması için gereken en az tahta köşesi. */
    val boardMinCorners: Int = 8,
    /** Ayarlama için toplanacak görüntü sayısı. */
    val calibrationTargetViews: Int = 40,
)

/** Küp/kutu yüzü: marker'ın dışa baktığı yön (robot çerçevesinde). */
enum class Face { FRONT, RIGHT, BACK, LEFT, TOP }

/** Robottaki bir marker: ID, yüzü ve merkezinin robot çerçevesindeki yeri (mm). */
data class RobotMarker(val id: Int, val face: Face, val centerMm: DoubleArray) {
    override fun equals(other: Any?) =
        other is RobotMarker && id == other.id && face == other.face && centerMm.contentEquals(other.centerMm)

    override fun hashCode() = 31 * (31 * id + face.hashCode()) + centerMm.contentHashCode()
}

/** Robot konumunun hangi marker'lardan hesaplanacağı. */
enum class RobotMarkerUse { SIDE_ONLY, TOP_ONLY, BOTH }
