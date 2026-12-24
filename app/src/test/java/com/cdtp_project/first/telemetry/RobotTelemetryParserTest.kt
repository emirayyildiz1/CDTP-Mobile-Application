package com.cdtp_project.first.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Karşıladığı gereksinimler: G-03, G-04 (robot satırı, bozuk bildirim). */
class RobotTelemetryParserTest {
    private val parser = RobotTelemetryParser(RobotBleConfig())

    @Test
    fun gecerliSatir() {
        val expected = RobotTelemetry(152, 152_034, 78, -1.25f, 9)
        assertEquals(expected, parser.parse("152,152034,78,-1.25", 9))
        assertEquals("Sondaki satır sonu yok sayılır", expected, parser.parse("152,152034,78,-1.25\n", 9))
        assertEquals(expected, parser.parse("152,152034,78,-1.25\r\n", 9))
    }

    @Test
    fun sinirDegerleri_gecerli() {
        listOf("0,0,0,-90", "1,1,100,90.0").forEach { assertNotNull(it, parser.parse(it, 0)) }
    }

    @Test
    fun bozukSatirlar_null() {
        listOf(
            "", "\n",
            "152,152034,78", "152,152034,78,-1.25,11870", "152,152034,78,",
            "15a,152034,78,-1.25", "152,152034,78,S",
            "152,152034,78,-1,25",
            "152,152034,78.0,-1.25",
            "152,152034,101,0.0", "152,152034,-1,0.0", "152,152034,78,90.1", "152,152034,78,-95",
            "-1,152034,78,0.0", "1,-1,78,0.0",
            "152,152034,78,NaN", "152,152034,78,1e1", " 152,152034,78,0.0",
            "99999999999999999999,1,78,0.0",
            "1,1,78," + "0".repeat(130),
        ).forEach { assertNull(it, parser.parse(it, 0)) }
    }
}
