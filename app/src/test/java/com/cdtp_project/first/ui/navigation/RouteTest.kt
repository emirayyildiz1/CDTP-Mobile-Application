package com.cdtp_project.first.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Karşıladığı gereksinim: G-18 (ekranlar: Bağlantı, Görev seçimi, Canlı izleme, Sonuç, Geçmiş,
 * Geliştirici; Geliştirici'ye Ayarlar üzerinden girilir).
 */
class RouteTest {

    @Test
    fun altiEkranVeAyarlar_tanimli() {
        assertEquals(
            setOf(
                Route.Connection,
                Route.TaskSelect,
                Route.Live,
                Route.Result,
                Route.History,
                Route.Settings,
                Route.Developer,
                // Görüntü işleme modülü (Ayarlar üzerinden girilir)
                Route.VisionTest,
                Route.Calibration,
            ),
            Route.entries.toSet(),
        )
    }

    @Test
    fun yollarBenzersiz() {
        assertEquals(Route.entries.size, Route.entries.map { it.path }.toSet().size)
    }

    @Test
    fun baslangicEkrani_baglanti() {
        assertEquals(Route.Connection, Route.Start)
    }
}
