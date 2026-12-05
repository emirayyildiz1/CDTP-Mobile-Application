package com.cdtp_project.first.ui.navigation

/** Uygulamanın ekranları ve navigasyon yolları. */
enum class Route(val path: String) {
    Connection("baglanti"),
    TaskSelect("gorev-secimi"),
    Live("canli-izleme"),
    Result("sonuc"),
    History("gecmis"),
    Settings("ayarlar"),
    Developer("gelistirici"),
    VisionTest("kamera-testi"),
    Calibration("kamera-ayarlamasi");

    companion object {
        val Start = Connection
    }
}
