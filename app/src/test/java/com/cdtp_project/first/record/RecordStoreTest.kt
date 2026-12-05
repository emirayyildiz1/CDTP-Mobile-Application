package com.cdtp_project.first.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Dosyaya yazılan kaydın geri okunup doğrulanması (yazma → okuma yolunun tamamı). */
class RecordStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun writeSession(root: File, id: String): SessionLog = SessionLog.create(root, id).apply {
        append(EventType.TEST_STARTED, 1_000, mapOf("task" to "GUIDE_FORWARD"))
        // Gövdede kendi "seq" ve "type" alanı olan olaylar: olayın sırası bunlarla karışmamalı.
        append(EventType.TELEMETRY, 1_010, mapOf("seq" to 500, "t_ms" to 120_000, "tilt_deg" to 0.4, "battery_pct" to 78))
        append(EventType.MALFORMED_LINE, 1_020, mapOf("text" to "7,7000,78", "reason" to "FIELD_COUNT", "type" to "X"))
        append(EventType.TELEMETRY, 2_010, mapOf("seq" to 501, "t_ms" to 121_000, "tilt_deg" to -0.2, "battery_pct" to 78))
        append(EventType.DECISION, 3_000, mapOf("verdict" to "PASSED"))
        append(EventType.NOTE, 4_000, mapOf("text" to "seq 3 \"type\":\"DECISION\""))
    }

    @Test fun writtenSessionVerifiesAndKeepsEventOrder() {
        val root = tmp.newFolder("records")
        writeSession(root, "s1")
        val s = RecordStore.load(root, "s1")!!
        assertTrue("zincir doğrulanmalı, bozuk: ${s.brokenAt}", s.verified)
        assertEquals((0L..5L).toList(), s.events.map { it.seq })
        assertEquals(
            listOf("TEST_STARTED", "TELEMETRY", "MALFORMED_LINE", "TELEMETRY", "DECISION", "NOTE"),
            s.events.map { it.type },
        )
    }

    @Test fun editedLineIsDetected() {
        val root = tmp.newFolder("records")
        writeSession(root, "s2")
        val f = File(root, "s2/events.log")
        f.writeText(f.readText().replace("\"verdict\":\"PASSED\"", "\"verdict\":\"FAILED\""))
        val s = RecordStore.load(root, "s2")!!
        assertFalse(s.verified)
        assertEquals(4, s.brokenAt)
    }

    @Test fun deletedLineIsDetected() {
        val root = tmp.newFolder("records")
        writeSession(root, "s3")
        val f = File(root, "s3/events.log")
        f.writeText(f.readLines().filterIndexed { i, _ -> i != 2 }.joinToString("\n", postfix = "\n"))
        assertEquals(2, RecordStore.load(root, "s3")!!.brokenAt)
    }

    @Test fun reopenedLogContinuesTheChain() {
        val root = tmp.newFolder("records")
        writeSession(root, "s4")
        SessionLog.reopen(root, "s4")!!.append(EventType.NOTE, 5_000, mapOf("text" to "ikinci not"))
        val s = RecordStore.load(root, "s4")!!
        assertTrue(s.verified)
        assertEquals(7, s.events.size)
    }
}
