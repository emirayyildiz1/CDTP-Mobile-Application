package com.cdtp_project.first.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File

/** Raporun bir ölçüt satırı. */
data class ReportCriterion(val name: String, val measured: String, val threshold: String, val status: String, val met: Boolean?)

/** Raporun içeriği. Hepsi değiştirilemez kayıttan (olay zinciri) okunur. */
data class ReportData(
    val title: String,
    val task: String,
    val sessionId: String,
    val startText: String,
    val device: String,
    val appVersion: String,
    val passed: Boolean,
    val criteria: List<ReportCriterion>,
    val measurements: List<Pair<String, String>>,
    val telemetry: List<Pair<String, String>>,
    val camera: List<Pair<String, String>>,
    val timeline: List<Pair<String, String>>,
    val notes: List<String>,
    val lastHash: String,
    val verified: Boolean,
)

/**
 * PDF rapor (prompt.txt bölüm 8): başlık, karar ve ölçütler, ölçümler, telemetri özeti,
 * zaman çizelgesi, son hash ve "değiştirilemez kayıttan üretildi" notu. Android PdfDocument.
 */
object ReportBuilder {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    fun write(data: ReportData, out: File) {
        val doc = PdfDocument()
        val ctx = Ctx(doc)
        ctx.newPage()

        ctx.text(data.title, 18f, bold = true)
        ctx.text("${data.task} · ${data.startText}", 11f, color = GRAY)
        ctx.text("Cihaz: ${data.device} · Uygulama ${data.appVersion} · Oturum ${data.sessionId}", 9f, color = GRAY)
        ctx.gap(8f)

        ctx.text(if (data.passed) "GEÇTİ" else "KALDI", 30f, bold = true, color = if (data.passed) GREEN else RED)
        ctx.gap(6f)

        ctx.section("Ölçütler")
        ctx.row(listOf("Ölçüt", "Ölçülen", "Eşik", "Durum"), bold = true)
        data.criteria.forEach {
            ctx.row(
                listOf(it.name, it.measured, it.threshold, it.status),
                color = when (it.met) { true -> GREEN; false -> RED; null -> GRAY },
                colorColumn = 3,
            )
        }

        if (data.measurements.isNotEmpty()) { ctx.section("Ölçümler"); data.measurements.forEach { ctx.kv(it) } }
        if (data.telemetry.isNotEmpty()) { ctx.section("Telemetri özeti"); data.telemetry.forEach { ctx.kv(it) } }
        if (data.camera.isNotEmpty()) { ctx.section("Kamera"); data.camera.forEach { ctx.kv(it) } }
        if (data.timeline.isNotEmpty()) { ctx.section("Zaman çizelgesi"); data.timeline.forEach { ctx.kv(it) } }
        if (data.notes.isNotEmpty()) { ctx.section("Notlar (kararı etkilemez)"); data.notes.forEach { ctx.text(it, 10f) } }

        ctx.section("Kayıt bütünlüğü")
        ctx.text("Bu rapor değiştirilemez kayıttan üretilmiştir. Karar sonradan elle değiştirilemez.", 10f)
        ctx.text("Kayıt zinciri: " + if (data.verified) "doğrulandı" else "BOZUK", 10f, color = if (data.verified) GREEN else RED)
        ctx.text("Son hash: ${data.lastHash}", 8f, color = GRAY)

        ctx.finishPage()
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    private val GREEN = Color.rgb(21, 128, 61)
    private val RED = Color.rgb(185, 28, 28)
    private val GRAY = Color.rgb(100, 100, 100)

    private class Ctx(val doc: PdfDocument) {
        var page: PdfDocument.Page? = null
        var y = M
        var pageNo = 0
        val paint = Paint().apply { isAntiAlias = true }

        fun newPage() {
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
        }

        fun finishPage() {
            page?.let { doc.finishPage(it) }
            page = null
        }

        fun ensure(h: Float) {
            if (y + h > H - M) { finishPage(); newPage() }
        }

        fun gap(h: Float) { y += h }

        fun setFont(size: Float, bold: Boolean, color: Int) {
            paint.textSize = size
            paint.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            paint.color = color
        }

        fun text(s: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK) {
            setFont(size, bold, color)
            for (line in wrap(s, W - 2 * M)) {
                ensure(size * 1.4f)
                y += size * 1.2f
                page!!.canvas.drawText(line, M, y, paint)
                y += size * 0.2f
            }
        }

        fun section(title: String) {
            gap(8f)
            ensure(30f)
            text(title, 12f, bold = true)
            paint.color = Color.LTGRAY
            page!!.canvas.drawLine(M, y + 2, W - M, y + 2, paint)
            gap(6f)
        }

        fun kv(p: Pair<String, String>) = row(listOf(p.first, p.second), widths = floatArrayOf(0.4f, 0.6f))

        fun row(
            cells: List<String>, bold: Boolean = false, color: Int = Color.BLACK, colorColumn: Int = -1,
            widths: FloatArray = floatArrayOf(0.3f, 0.25f, 0.25f, 0.2f),
        ) {
            val size = 10f
            val total = W - 2 * M
            val wrapped = cells.mapIndexed { i, c -> setFont(size, bold, Color.BLACK); wrap(c, total * widths[i] - 6) }
            val lines = wrapped.maxOf { it.size }
            ensure(lines * size * 1.4f + 4)
            var x = M
            cells.indices.forEach { i ->
                setFont(size, bold, if (i == colorColumn) color else Color.BLACK)
                wrapped[i].forEachIndexed { k, line -> page!!.canvas.drawText(line, x, y + size * 1.2f + k * size * 1.4f, paint) }
                x += total * widths[i]
            }
            y += lines * size * 1.4f + 4
        }

        fun wrap(s: String, width: Float): List<String> {
            val out = ArrayList<String>()
            var cur = ""
            for (word in s.split(' ')) {
                val cand = if (cur.isEmpty()) word else "$cur $word"
                if (paint.measureText(cand) <= width || cur.isEmpty()) cur = cand else { out += cur; cur = word }
            }
            if (cur.isNotEmpty() || out.isEmpty()) out += cur
            return out
        }
    }
}
