package com.cdtp_project.first.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Karşıladığı gereksinimler: G-08 (canlı izleme gösterimi: sayaç mm:ss.s, son veri yaşı),
 * G-19 (birimler her zaman yazılır, Türkçe ondalık virgül).
 */
class FormatsTest {

    @Test
    fun sayac_mmSsOndalik() {
        assertEquals("00:00.0", Formats.timer(0))
        assertEquals("00:29.9", Formats.timer(29_949))
        assertEquals("00:30.0", Formats.timer(30_000))
        assertEquals("01:05.4", Formats.timer(65_480))
        assertEquals("99:59.9", Formats.timer(5_999_999))
    }

    @Test
    fun sayac_negatifSifirGosterilir() {
        assertEquals("00:00.0", Formats.timer(-5))
    }

    @Test
    fun saniye_turkceOndalik() {
        assertEquals("0,4 s", Formats.seconds(400))
        assertEquals("2,4 s", Formats.seconds(2_449))
        assertEquals("12,0 s", Formats.seconds(12_000))
    }

    @Test
    fun egim_birOndalik_isaretli() {
        assertEquals("-1,3", Formats.tilt(-1.26f))
        assertEquals("0,0", Formats.tilt(0f))
        assertEquals("0,0", Formats.tilt(-0.01f))
        assertEquals("12,5", Formats.tilt(12.5f))
    }

    @Test
    fun yalinSayi_gereksizSifirYok() {
        assertEquals("30", Formats.plain(30f))
        assertEquals("0,8", Formats.plain(0.8f))
        assertEquals("1,2", Formats.plain(1.2f))
        assertEquals("5", Formats.plainSeconds(5_000))
        assertEquals("2,5", Formats.plainSeconds(2_500))
    }

    @Test
    fun metre_ikiOndalik() {
        assertEquals("0,80 m", Formats.meters(0.8f))
        assertEquals("1,21 m", Formats.meters(1.21f))
    }

    @Test
    fun birimsizDegerler_kutucuklarIcin() {
        assertEquals("0,4", Formats.secondsValue(449))
        assertEquals("1,00", Formats.intervalValue(1_003))
        assertEquals("0,95", Formats.intervalValue(951))
    }

    @Test
    fun robotSuresi_saatVarsaSaatli() {
        assertEquals("00:00", Formats.uptime(0))
        assertEquals("02:32", Formats.uptime(152_034))
        assertEquals("1:02:03", Formats.uptime(3_723_000))
    }
}
