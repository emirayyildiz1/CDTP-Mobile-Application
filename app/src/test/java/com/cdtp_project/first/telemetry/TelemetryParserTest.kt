package com.cdtp_project.first.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Karşılanan gereksinimler: G-03 (satır biçimi), G-04 (bozuk satır çökertmez). */
class TelemetryParserTest {

    private fun success(line: String): TelemetrySample {
        val result = TelemetryParser.parse(line)
        assertTrue("Başarılı bekleniyordu: $result", result is ParseResult.Success)
        return (result as ParseResult.Success).sample
    }

    private fun assertFailure(line: String, reason: ParseResult.Reason) {
        val result = TelemetryParser.parse(line)
        assertTrue("Hata bekleniyordu: $result", result is ParseResult.Failure)
        assertEquals(reason, (result as ParseResult.Failure).reason)
    }

    // --- Geçerli satırlar ---

    @Test
    fun ornekSatir() {
        assertEquals(TelemetrySample(152, 152034, 78, -1.25), success("152,152034,78,-1.25"))
    }

    @Test
    fun satirSonuCrLfVeBosluk() {
        assertEquals(TelemetrySample(1, 1000, 50, 0.0), success(" 1, 1000 ,50,0\r\n"))
    }

    @Test
    fun sinirDegerler() {
        assertEquals(0, success("0,0,0,90").batteryPct)
        assertEquals(100, success("0,0,100,-90.0").batteryPct)
        assertEquals(3.5, success("0,0,10,+3.5").tiltDeg, 0.0)
    }

    // --- Bozuk satırlar ---

    @Test
    fun bosSatir() {
        assertFailure("", ParseResult.Reason.EMPTY)
        assertFailure("   \r\n", ParseResult.Reason.EMPTY)
    }

    @Test
    fun sayiOlmayanAlanlar() {
        assertFailure("abc,1000,50,1.0", ParseResult.Reason.INVALID_NUMBER)
        assertFailure("1,1000,5x,1.0", ParseResult.Reason.INVALID_NUMBER)
        assertFailure("1,1000,50,1,5", ParseResult.Reason.WRONG_FIELD_COUNT) // virgüllü ondalık
        assertFailure("1,1000,50.5,1.0", ParseResult.Reason.INVALID_NUMBER) // pil tam sayı olmalı
        assertFailure("1,1000,50,NaN", ParseResult.Reason.INVALID_NUMBER)
        assertFailure("1,1000,50,Infinity", ParseResult.Reason.INVALID_NUMBER)
        assertFailure("-1,1000,50,1.0", ParseResult.Reason.INVALID_NUMBER)
        assertFailure("99999999999999999999,1000,50,1.0", ParseResult.Reason.INVALID_NUMBER)
    }

    // --- Eksik alanlar ---

    @Test
    fun eksikVeFazlaAlan() {
        assertFailure("1,1000,50", ParseResult.Reason.WRONG_FIELD_COUNT)
        assertFailure("1,1000,,1.0", ParseResult.Reason.WRONG_FIELD_COUNT)
        assertFailure("1,1000,50,1.0,9", ParseResult.Reason.WRONG_FIELD_COUNT)
        assertFailure("1,1000,50,", ParseResult.Reason.WRONG_FIELD_COUNT)
    }

    // --- Aralık dışı değerler ---

    @Test
    fun aralikDisi() {
        assertFailure("1,1000,101,1.0", ParseResult.Reason.OUT_OF_RANGE)
        assertFailure("1,1000,50,90.01", ParseResult.Reason.OUT_OF_RANGE)
        assertFailure("1,1000,50,-180", ParseResult.Reason.OUT_OF_RANGE)
    }
}
