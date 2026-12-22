package com.cdtp_project.first.telemetry

import com.cdtp_project.first.telemetry.ParseResult.Malformed
import com.cdtp_project.first.telemetry.ParseResult.Ok
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Karşıladığı gereksinimler: G-03 (satır biçimi, 4 veya 5 alan), G-04 (bozuk satır çökertmez,
 * satırın kendisiyle raporlanır), G-24 (sınırlar yapılandırmadan gelir).
 * prompt.txt bölüm 4 ve bölüm 11'deki zorunlu durumlar.
 */
class TelemetryParserTest {

    private val parser = TelemetryParser()
    private val now = 123_456L

    private fun ok(line: String): TelemetrySample {
        val r = parser.parse(line, now)
        assertTrue("Geçerli olmalıydı: '$line' → $r", r is Ok)
        return (r as Ok).sample
    }

    private fun malformed(line: String, reason: MalformedReason) {
        val r = parser.parse(line, now)
        assertTrue("Bozuk olmalıydı: '$line' → $r", r is Malformed)
        r as Malformed
        assertEquals(reason, r.reason)
        assertEquals("Bozuk satır kendisiyle birlikte raporlanır", line, r.line)
    }

    // --- Geçerli satırlar ---

    @Test
    fun dortAlanliSatir() {
        val s = ok("152,152034,78,-1.25")
        assertEquals(152L, s.seq)
        assertEquals(152_034L, s.robotTimeMs)
        assertEquals(78, s.batteryPct)
        assertEquals(-1.25f, s.tiltDeg!!, 0f)
        assertNull(s.batteryMv)
        assertEquals(now, s.receivedAtElapsedMs)
    }

    @Test
    fun besAlanliSatir() {
        val s = ok("153,153035,78,-0.98,11870")
        assertEquals(153L, s.seq)
        assertEquals(-0.98f, s.tiltDeg!!, 0f)
        assertEquals(11_870, s.batteryMv)
    }

    @Test
    fun crLfSonu_yokSayilir() {
        assertEquals(152L, ok("152,152034,78,-1.25\r\n").seq)
        assertEquals(152L, ok("152,152034,78,-1.25\r").seq)
        assertEquals(152L, ok("152,152034,78,-1.25\n").seq)
    }

    @Test
    fun tamSayiEgim_veArtiIsaretliEgim_gecerli() {
        assertEquals(3f, ok("1,1000,50,3").tiltDeg!!, 0f)
        assertEquals(2.5f, ok("1,1000,50,+2.5").tiltDeg!!, 0f)
    }

    @Test
    fun sinirDegerler_gecerli() {
        assertEquals(0, ok("0,0,0,0.0").batteryPct)
        assertEquals(100, ok("0,0,100,0.0").batteryPct)
        assertEquals(90f, ok("0,0,50,90").tiltDeg!!, 0f)
        assertEquals(-90f, ok("0,0,50,-90.0").tiltDeg!!, 0f)
    }

    @Test
    fun tamOlarak128Karakter_gecerli() {
        val base = "1,1000,50,1."
        val line = base + "0".repeat(128 - base.length)
        assertEquals(128, line.length)
        ok(line)
    }

    // --- Alan sayısı ---

    @Test
    fun eksikAlan_bozuk() = malformed("152,152034,78", MalformedReason.FIELD_COUNT)

    @Test
    fun fazlaAlan_bozuk() = malformed("152,152034,78,-1.25,11870,9", MalformedReason.FIELD_COUNT)

    @Test
    fun bosSatir_bozuk() {
        malformed("", MalformedReason.EMPTY)
        malformed("\r\n", MalformedReason.EMPTY)
    }

    @Test
    fun bosAlan_bozuk() = malformed("152,,78,-1.25", MalformedReason.NOT_A_NUMBER)

    // --- Sayıya çevrilemeyen alanlar ---

    @Test
    fun harf_bozuk() {
        malformed("15a,152034,78,-1.25", MalformedReason.NOT_A_NUMBER)
        malformed("152,152034,78,abc", MalformedReason.NOT_A_NUMBER)
        malformed("152,152034,78,-1.25,12v", MalformedReason.NOT_A_NUMBER)
    }

    @Test
    fun ondalikYuzde_yuvarlanir_aralikYuvarlamadanOnceDenetlenir() {
        assertEquals(79, ok("152,152034,78.5,-1.25").batteryPct)
        malformed("152,152034,100.4,S", MalformedReason.OUT_OF_RANGE)
        malformed("152,152034,-0.4,S", MalformedReason.OUT_OF_RANGE)
    }

    // --- ESP32 yazılımının satırı: seq,t_ms,battery_pct,command ---

    @Test
    fun komutluSatir_egimBilinmiyor() {
        val s = ok("12,12034,85.0,S")
        assertEquals(12L, s.seq)
        assertEquals(12_034L, s.robotTimeMs)
        assertEquals(85, s.batteryPct)
        assertEquals(RobotCommand.STOP, s.command)
        assertNull(s.tiltDeg)
        assertNull(s.batteryMv)
        assertEquals(
            RobotCommand.entries,
            listOf("F", "B", "L", "R", "S").map { ok("1,1000,85.0,$it").command },
        )
        assertNull(ok("152,152034,78,-1.25").command)
    }

    @Test
    fun pilsizKomutluSatir_pilBilinmiyor() {
        val s = ok("12,12034,S")
        assertEquals(12L, s.seq)
        assertEquals(12_034L, s.robotTimeMs)
        assertEquals(RobotCommand.STOP, s.command)
        assertNull(s.batteryPct)
        assertNull(s.tiltDeg)
    }

    @Test
    fun gecersizKomut_kesilmisSatir_fazlaAlan_bozuk() {
        malformed("1,1000,85.0,X", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,85.0,s", MalformedReason.NOT_A_NUMBER)
        malformed("10000,10000000,85.0,", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,85.0,0.5,11870,S", MalformedReason.FIELD_COUNT)
        malformed("1000,S", MalformedReason.FIELD_COUNT)
        malformed("1,1000,X", MalformedReason.FIELD_COUNT)
    }

    @Test
    fun virgulluOndalik_altiAlan_bozuk() =
        malformed("153,153035,78,-0,98,11870", MalformedReason.FIELD_COUNT)

    /**
     * Bilinen sınırlama (açık soru): battery_mv yokken virgüllü ondalık 5 alan üretir ve
     * sözdizimi olarak geçerli bir 5 alanlı satırdan ayırt edilemez ("-1,25" → eğim -1, mV 25).
     * Protokolde battery_mv için aralık tanımlanırsa bu satır reddedilir.
     */
    @Test
    fun virgulluOndalik_besAlan_sozdizimiGecerliSayilir() {
        val s = ok("152,152034,78,-1,25")
        assertEquals(-1f, s.tiltDeg!!, 0f)
        assertEquals(25, s.batteryMv)
    }

    @Test
    fun javaSayiBicimleri_kabulEdilmez() {
        // Float.parseFloat bunları kabul ederdi; protokol yalnız düz ondalık sayı ister.
        malformed("1,1000,50,NaN", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,50,Infinity", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,50,1.5f", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,50,1e1", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,50,.5", MalformedReason.NOT_A_NUMBER)
        malformed("1,1000,50,5.", MalformedReason.NOT_A_NUMBER)
    }

    @Test
    fun bosluklu_alan_bozuk() = malformed("152, 152034,78,-1.25", MalformedReason.NOT_A_NUMBER)

    @Test
    fun longTasmasi_bozuk() =
        malformed("99999999999999999999,1000,50,0.0", MalformedReason.NOT_A_NUMBER)

    // --- Aralık dışı değerler ---

    @Test
    fun negatifSeq_bozuk() = malformed("-1,1000,50,0.0", MalformedReason.OUT_OF_RANGE)

    @Test
    fun negatifZaman_bozuk() = malformed("1,-1000,50,0.0", MalformedReason.OUT_OF_RANGE)

    @Test
    fun pilYuzdesiAralikDisi_bozuk() {
        malformed("1,1000,101,0.0", MalformedReason.OUT_OF_RANGE)
        malformed("1,1000,-1,0.0", MalformedReason.OUT_OF_RANGE)
    }

    @Test
    fun egimAralikDisi_bozuk() {
        malformed("1,1000,50,90.01", MalformedReason.OUT_OF_RANGE)
        malformed("1,1000,50,-91", MalformedReason.OUT_OF_RANGE)
    }

    // --- Uzunluk ---

    @Test
    fun uzunSatir_bozuk() {
        val base = "1,1000,50,1."
        val line = base + "0".repeat(129 - base.length)
        assertEquals(129, line.length)
        malformed(line, MalformedReason.TOO_LONG)
    }

    // --- Dayanıklılık ---

    @Test
    fun rastgeleGirdi_asla_istisnaFirlatmaz() {
        val rnd = java.util.Random(42)
        val alphabet = "0123456789,.-+\r\n aZ\u0000ç"
        repeat(10_000) {
            val len = rnd.nextInt(140)
            val line = buildString { repeat(len) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
            parser.parse(line, now) // istisna fırlatırsa test düşer
        }
    }
}
