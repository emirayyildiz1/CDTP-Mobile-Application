package com.cdtp_project.first.telemetry

import com.cdtp_project.first.telemetry.LineAssembler.Chunk
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Karşıladığı gereksinimler: G-03 (SPP bayt akışından satır çıkarma: yarım satırlar birleşir),
 * G-04 (128 karakteri aşan satır bozuk sayılır ve tampon temizlenir).
 * prompt.txt bölüm 4 ve bölüm 6 ("satır biriktirme tamponu elle yönetilir").
 */
class LineAssemblerTest {

    private val asm = LineAssembler(maxLineLength = 128)

    private fun feed(s: String) = asm.feed(s.toByteArray(Charsets.US_ASCII))

    @Test
    fun tekParcadaTamSatir() {
        assertEquals(listOf(Chunk.Line("1,1000,50,0.5")), feed("1,1000,50,0.5\n"))
    }

    @Test
    fun yarimSatirlar_birlesir() {
        assertEquals(emptyList<Chunk>(), feed("1,10"))
        assertEquals(emptyList<Chunk>(), feed("00,50"))
        assertEquals(listOf(Chunk.Line("1,1000,50,0.5")), feed(",0.5\n2,20"))
        assertEquals(listOf(Chunk.Line("2,2000,50,0.4")), feed("00,50,0.4\n"))
    }

    @Test
    fun birParcadaBirdenCokSatir() {
        assertEquals(
            listOf(Chunk.Line("1,1000,50,0.5"), Chunk.Line("2,2000,50,0.4")),
            feed("1,1000,50,0.5\n2,2000,50,0.4\n"),
        )
    }

    @Test
    fun crYokSayilir() {
        assertEquals(listOf(Chunk.Line("1,1000,50,0.5")), feed("1,1000,50,0.5\r\n"))
        assertEquals(listOf(Chunk.Line("1,1000,50,0.5")), feed("1,1000,\r50,0.5\n"))
    }

    @Test
    fun bosSatir_bosSatirOlarakGecer_parserBozukSayar() {
        assertEquals(listOf(Chunk.Line("")), feed("\n"))
    }

    @Test
    fun tamOlarak128Karakter_gecerliSatir() {
        val line = "x".repeat(128)
        assertEquals(listOf(Chunk.Line(line)), feed("$line\n"))
    }

    @Test
    fun uzunSatir_tasmaVerir_tamponTemizlenir_sonrakiSatirSaglam() {
        val longPart = "y".repeat(200)
        val out = feed(longPart) + feed("zzz\n1,1000,50,0.5\n")
        assertEquals(2, out.size)
        val overflow = out[0] as Chunk.Overflow
        assertEquals("Taşan satırın ilk 129 karakteri kayda geçer", "y".repeat(129), overflow.head)
        assertEquals(Chunk.Line("1,1000,50,0.5"), out[1])
    }

    @Test
    fun tasmaSonrasi_satirSonuGelmedenYeniVeri_atlanir() {
        feed("y".repeat(129))
        assertEquals(emptyList<Chunk>(), feed("1,1000,50,0.5")) // aynı uzun satırın devamı
        assertEquals(emptyList<Chunk>(), feed("\n"))
        assertEquals(listOf(Chunk.Line("2,2000,50,0.4")), feed("2,2000,50,0.4\n"))
    }

    @Test
    fun reset_yarimSatiriAtar() {
        feed("1,10")
        asm.reset()
        assertEquals(listOf(Chunk.Line("2,2000,50,0.4")), feed("2,2000,50,0.4\n"))
    }

    @Test
    fun asciiDisiBayt_cokertmez() {
        val bytes = byteArrayOf(0xC3.toByte(), 0xA7.toByte(), '\n'.code.toByte())
        assertEquals(1, asm.feed(bytes).size)
    }
}
