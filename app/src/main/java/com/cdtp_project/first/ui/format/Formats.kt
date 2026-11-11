package com.cdtp_project.first.ui.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Ekranda ve raporda gösterilen sayıların biçimi. Ondalık ayırıcı Türkçe virgüldür;
 * sayaç kronometre gibi `mm:ss.s` yazılır. Süreler kesilerek (aşağı) gösterilir ki
 * 29,95 s "30,0" görünüp eşiği sağlamış izlenimi vermesin.
 */
object Formats {

    fun timer(elapsedMs: Long): String {
        val tenths = elapsedMs.coerceAtLeast(0) / 100
        val minutes = tenths / 600
        val seconds = (tenths / 10) % 60
        val tenth = tenths % 10
        return String.format(Locale.ROOT, "%02d:%02d.%d", minutes, seconds, tenth)
    }

    /** Örn. "0,4 s". */
    fun seconds(ms: Long): String {
        val tenths = ms.coerceAtLeast(0) / 100
        return "${tenths / 10},${tenths % 10} s"
    }

    /** Eğim, bir ondalık, birimsiz (birim ayrı yazılır). Örn. "-1,3". */
    fun tilt(deg: Float): String = decimal(deg, 1)

    /** Örn. "0,80 m". */
    fun meters(m: Float): String = decimal(m, 2) + " m"

    /** Yapılandırma değeri, gereksiz sıfırsız. Örn. 30f → "30", 0.8f → "0,8". */
    fun plain(value: Float): String =
        BigDecimal(value.toString()).stripTrailingZeros().toPlainString().replace('.', ',')

    /** Milisaniyeyi yalın saniyeye çevirir. Örn. 5000 → "5". */
    fun plainSeconds(ms: Long): String =
        BigDecimal(ms).movePointLeft(3).stripTrailingZeros().toPlainString().replace('.', ',')

    private fun decimal(value: Float, scale: Int): String {
        val rounded = BigDecimal(value.toString()).setScale(scale, RoundingMode.HALF_UP)
        val text = rounded.toPlainString().replace('.', ',')
        // "-0,0" yerine "0,0".
        return if (rounded.signum() == 0) text.removePrefix("-") else text
    }
}
