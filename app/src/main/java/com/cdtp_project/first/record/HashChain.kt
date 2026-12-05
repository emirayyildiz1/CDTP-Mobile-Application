package com.cdtp_project.first.record

import java.security.MessageDigest

/** Zincirdeki bir olay. [payload], olayın kanonik JSON metnidir; hash bu metnin üstünden alınır. */
data class ChainedEvent(val seq: Long, val type: String, val payload: String, val prevHash: String, val hash: String)

/**
 * Hash zinciri (prompt.txt bölüm 8): hash = SHA-256(prevHash + kanonik JSON(olay)). İlk olayın
 * prevHash'i oturum kimliğinden türetilir. Tek bir bayt değişirse [verify] bozulmayı bulur.
 * Not: root erişimli biri dosyayı değiştirebilir ama değişiklik tespit edilir; "elle geçti yapılamaz"
 * şartını arayüzde düzenleme olmaması + bu tespit karşılar.
 */
object HashChain {
    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Büyük dosyanın (video) SHA-256'sı, parça parça okunarak. */
    fun sha256File(f: java.io.File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun genesis(sessionId: String): String = sha256("CDTP|$sessionId")

    fun link(prevHash: String, payload: String): String = sha256(prevHash + payload)

    /** Olay gövdesinden kanonik yük: anahtarlar sıralı, boşluksuz. */
    fun payload(seq: Long, monoMs: Long, type: String, body: Map<String, Any?>): String =
        Canonical.json(mapOf("seq" to seq, "mono_ms" to monoMs, "type" to type, "body" to body))

    /** Zinciri baştan hesaplar. Dönen değer: bozuk ilk olayın sırası, zincir sağlamsa `null`. */
    fun verify(sessionId: String, events: List<ChainedEvent>): Int? {
        var prev = genesis(sessionId)
        events.forEachIndexed { i, e ->
            if (e.prevHash != prev || link(prev, e.payload) != e.hash || e.seq != i.toLong()) return i
            prev = e.hash
        }
        return null
    }
}

/** Kanonik JSON: sıralı anahtarlar, sabit sayı biçimi, boşluk yok. */
object Canonical {
    fun json(v: Any?): String = StringBuilder().also { write(it, v) }.toString()

    private fun write(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> string(sb, v)
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v)
            is Float -> if (v.isFinite()) sb.append(v.toString()) else sb.append("null")
            is Double -> if (v.isFinite()) sb.append(v.toString()) else sb.append("null")
            is Enum<*> -> string(sb, v.name)
            is Map<*, *> -> {
                sb.append('{')
                v.entries.sortedBy { it.key.toString() }.forEachIndexed { i, (k, x) ->
                    if (i > 0) sb.append(',')
                    string(sb, k.toString()); sb.append(':'); write(sb, x)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                v.forEachIndexed { i, x -> if (i > 0) sb.append(','); write(sb, x) }
                sb.append(']')
            }
            else -> string(sb, v.toString())
        }
    }

    private fun string(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
    }
}
