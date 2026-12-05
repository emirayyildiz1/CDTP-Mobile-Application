package com.cdtp_project.first

import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.telemetry.ProtocolConfig
import com.cdtp_project.first.vision.VisionConfig

/**
 * Uygulamadaki tüm ayarlanabilir değerlerin tek yeri (prompt.txt bölüm 0).
 * Eşik, süre, UUID ve protokol alan sırası gibi değerler koda dağılmaz; buraya eklenir.
 */
object AppConfig {
    /** Geliştirici ekranını açmak için Ayarlar'daki sürüm satırına dokunma sayısı. */
    const val DEV_UNLOCK_TAPS = 7

    /** Telemetri protokolü (bölüm 4). Robot tarafıyla onaylanmadan değiştirilmez. */
    val protocol = ProtocolConfig()

    /** Görev eşikleri (bölüm 7). Ekip onayı olmadan değiştirilmez. */
    val evaluation = EvaluationConfig()

    /** Görüntü işleme (marker'lar, eşikler). Robot ve istasyon gelince ölçülerle güncellenir. */
    val vision = VisionConfig()
}
