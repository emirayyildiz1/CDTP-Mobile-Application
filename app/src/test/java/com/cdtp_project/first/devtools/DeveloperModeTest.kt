package com.cdtp_project.first.devtools

import com.cdtp_project.first.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Karşıladığı gereksinim: G-18 (Geliştirici ekranı gizlidir; sürüm satırına 7 kez dokununca açılır).
 */
class DeveloperModeTest {

    @Test
    fun baslangicta_kapali() {
        assertFalse(DeveloperMode(requiredTaps = 7).enabled.value)
    }

    @Test
    fun altiDokunus_acmaz_yedinciDokunus_acar() {
        val mode = DeveloperMode(requiredTaps = 7)
        repeat(6) {
            assertFalse(mode.onVersionTapped())
            assertFalse(mode.enabled.value)
        }
        assertTrue(mode.onVersionTapped())
        assertTrue(mode.enabled.value)
    }

    @Test
    fun acildiktanSonraDokunus_acikKalir_yenidenAcildiDemez() {
        val mode = DeveloperMode(requiredTaps = 7)
        repeat(7) { mode.onVersionTapped() }
        assertFalse(mode.onVersionTapped())
        assertTrue(mode.enabled.value)
    }

    @Test
    fun yapilandirmadakiDokunusSayisi_yedi() {
        assertEquals(7, AppConfig.DEV_UNLOCK_TAPS)
    }
}
