package com.cdtp_project.first.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Birim seviyesi: G-08 (sayaç gösterimi). */
class FormatTest {

    @Test
    fun sayacBicimi() {
        assertEquals("00:00.0", formatElapsed(0))
        assertEquals("00:01.2", formatElapsed(1_299))
        assertEquals("00:30.0", formatElapsed(30_000))
        assertEquals("01:05.5", formatElapsed(65_500))
        assertEquals("61:00.0", formatElapsed(3_660_000))
    }

    @Test
    fun negatifSure_sifirGosterilir() {
        assertEquals("00:00.0", formatElapsed(-5))
    }
}
