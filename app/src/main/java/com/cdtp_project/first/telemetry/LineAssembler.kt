package com.cdtp_project.first.telemetry

/**
 * BLE bildirimlerinin bayt akışından satır çıkaran tampon (prompt.txt bölüm 4 ve 6).
 * Bir satır birden çok bildirime bölünebilir: yarım gelen satırlar birleştirilir, `\r` yok sayılır.
 * [maxLineLength] karakteri aşan satır [Chunk.Overflow] olarak bir kez bildirilir, tampon
 * temizlenir ve o satırın geri kalanı bir sonraki `\n`'e kadar atlanır.
 *
 * Saf mantık; G/Ç yapmaz, thread güvenli değildir (tek okuma döngüsünden çağrılır).
 */
class LineAssembler(private val maxLineLength: Int) {

    sealed interface Chunk {
        /** Satır sonu karakterleri olmadan tam satır. Parser'a verilir. */
        data class Line(val text: String) : Chunk

        /** Sınırı aşan satırın ilk `maxLineLength + 1` karakteri; olay kaydı içindir. */
        data class Overflow(val head: String) : Chunk
    }

    private val buffer = StringBuilder(maxLineLength + 1)
    private var discarding = false

    fun feed(bytes: ByteArray, length: Int = bytes.size): List<Chunk> {
        val out = ArrayList<Chunk>(2)
        for (i in 0 until length) {
            // ASCII protokolü: bayt doğrudan karaktere çevrilir, ASCII dışı bayt parser'da reddedilir.
            val c = (bytes[i].toInt() and 0xFF).toChar()
            when {
                c == '\n' -> {
                    if (!discarding) out += Chunk.Line(buffer.toString())
                    buffer.setLength(0)
                    discarding = false
                }
                c == '\r' || discarding -> Unit
                else -> {
                    buffer.append(c)
                    if (buffer.length > maxLineLength) {
                        out += Chunk.Overflow(buffer.toString())
                        buffer.setLength(0)
                        discarding = true
                    }
                }
            }
        }
        return out
    }

    /** Yeniden bağlanınca yarım kalmış satırı atar. */
    fun reset() {
        buffer.setLength(0)
        discarding = false
    }
}
