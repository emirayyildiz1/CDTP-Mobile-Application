package com.cdtp_project.first

import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.telemetry.ProtocolConfig
import com.cdtp_project.first.telemetry.RobotBleConfig

/**
 * Uygulamadaki tüm ayarlanabilir değerlerin tek yeri (prompt.txt bölüm 0).
 * Eşik, süre, UUID ve protokol alan sırası gibi değerler koda dağılmaz; buraya eklenir.
 */
object AppConfig {
    /** Geliştirici ekranını açmak için Ayarlar'daki sürüm satırına dokunma sayısı. */
    const val DEV_UNLOCK_TAPS = 7

    /** Eldivenin BLE protokolü. */
    val protocol = ProtocolConfig()

    /** Robotun BLE protokolü (prompt.md bölüm 4). UUID'ler henüz yer tutucudur. */
    val robotBle = RobotBleConfig()

    /** Görev eşikleri (bölüm 7). Ekip onayı olmadan değiştirilmez. */
    val evaluation = EvaluationConfig()
}
