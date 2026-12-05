package com.cdtp_project.first.record

import java.io.File

/** Olay türleri (prompt.txt bölüm 8). */
object EventType {
    const val TEST_STARTED = "TEST_STARTED"
    const val TELEMETRY = "TELEMETRY"
    const val VISION = "VISION"
    const val LINK_GAP = "LINK_GAP"
    const val MALFORMED_LINE = "MALFORMED_LINE"
    const val ROBOT_RESTART = "ROBOT_RESTART"
    const val RECONNECT_ATTEMPT = "RECONNECT_ATTEMPT"
    const val TEST_ENDED = "TEST_ENDED"
    const val DECISION = "DECISION"
    const val NOTE = "NOTE"
}

/**
 * Yalnız eklemeye açık oturum kaydı. Her olay bir satır: `hash<TAB>prevHash<TAB>kanonik JSON`.
 * Bu sınıfta güncelleme ve silme yoktur. Karar (DECISION) yazıldıktan sonra yalnız not eklenebilir.
 */
class SessionLog private constructor(val sessionId: String, val file: File) {
    private var seq = 0L
    private var lastHash = HashChain.genesis(sessionId)
    var decided = false; private set
    val lastHashValue get() = lastHash

    @Synchronized
    fun append(type: String, monoMs: Long, body: Map<String, Any?>): ChainedEvent {
        check(!decided || type == EventType.NOTE) { "Karar verilmiş oturuma yalnız not eklenebilir." }
        val payload = HashChain.payload(seq, monoMs, type, body)
        val hash = HashChain.link(lastHash, payload)
        val e = ChainedEvent(seq, type, payload, lastHash, hash)
        file.appendText("$hash\t$lastHash\t$payload\n")
        lastHash = hash
        seq++
        if (type == EventType.DECISION) decided = true
        return e
    }

    companion object {
        fun create(root: File, sessionId: String): SessionLog {
            val dir = File(root, sessionId)
            require(!dir.exists()) { "Oturum zaten var: $sessionId" }
            dir.mkdirs()
            return SessionLog(sessionId, File(dir, "events.log"))
        }

        /** Var olan oturuma devam (yalnız not eklemek için). */
        fun reopen(root: File, sessionId: String): SessionLog? {
            val f = File(File(root, sessionId), "events.log")
            if (!f.exists()) return null
            val events = RecordStore.parse(f)
            return SessionLog(sessionId, f).apply {
                seq = events.size.toLong()
                lastHash = events.lastOrNull()?.hash ?: HashChain.genesis(sessionId)
                decided = events.any { it.type == EventType.DECISION }
            }
        }
    }
}

/** Kayıtlı oturum: olaylar ve bütünlük sonucu. */
data class StoredSession(val sessionId: String, val dir: File, val events: List<ChainedEvent>, val brokenAt: Int?) {
    val verified get() = brokenAt == null
}

/** Uygulamanın kendi klasöründeki oturum kayıtları. Okuma ve doğrulama; değiştirme yok. */
object RecordStore {
    fun parse(f: File): List<ChainedEvent> = f.readLines().filter { it.isNotBlank() }.mapIndexed { i, line -> parseLine(i, line) }

    /**
     * Kanonik yükte anahtarlar sıralıdır: `{"body":{…},"mono_ms":…,"seq":…,"type":"…"}`. Olayın
     * kendi seq ve type'ı satırın SONUNDAN okunur; gövdedeki alanlar (ör. telemetri satırının
     * `seq`'i) karışmaz.
     */
    internal fun parseLine(i: Int, line: String): ChainedEvent {
        val parts = line.split('\t', limit = 3)
        val payload = parts.getOrElse(2) { "" }
        val tail = TAIL.find(payload)
        val seq = tail?.groupValues?.get(1)?.toLongOrNull() ?: -1L
        val type = tail?.groupValues?.get(2) ?: "?"
        return ChainedEvent(seq, type, payload, parts.getOrElse(1) { "" }, parts.getOrElse(0) { "" })
    }

    private val TAIL = Regex(",\"mono_ms\":-?\\d+,\"seq\":(\\d+),\"type\":\"([A-Z_]+)\"\\}$")

    fun load(root: File, sessionId: String): StoredSession? {
        val dir = File(root, sessionId)
        val f = File(dir, "events.log")
        if (!f.exists()) return null
        val events = parse(f)
        return StoredSession(sessionId, dir, events, HashChain.verify(sessionId, events))
    }

    fun list(root: File): List<StoredSession> =
        root.listFiles { it.isDirectory }.orEmpty().sortedByDescending { it.name }.mapNotNull { load(root, it.name) }
}
