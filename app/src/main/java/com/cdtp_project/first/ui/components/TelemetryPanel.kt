package com.cdtp_project.first.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.evaluation.EvaluationConfig
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.TelemetryReadout
import com.cdtp_project.first.ui.model.TiltBand
import com.cdtp_project.first.ui.model.label
import com.cdtp_project.first.ui.model.tiltBand
import com.cdtp_project.first.ui.theme.LocalPanelColors
import com.cdtp_project.first.ui.theme.LocalStatusColors
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/*
 * Ana ekrandaki telemetri paneli. Ölçüm cihazı ön paneli gibi: sayfadan bir ton ayrışan düz
 * kutular (gölge yok), büyük tabular değerler, vurgu renginde etiket ve göstergeler.
 * Durum renkleri (yeşil/amber/kırmızı) yalnız durum için ve her zaman yazıyla birlikte.
 */

private val TileShape = RoundedCornerShape(8.dp)
private val Gap = 8.dp

/** Bir kutunun durum satırı: ikon + yazı, kutu çerçevesi de bu renge döner. */
data class TileStatus(val level: StatusLevel, val text: String)

/**
 * İki grup: robottan gelen telemetri alanları ve bağlantı kalitesi. Değer yoksa "--".
 */
@Composable
fun TelemetryPanel(
    readout: TelemetryReadout,
    modifier: Modifier = Modifier,
    config: EvaluationConfig = AppConfig.evaluation,
) {
    val r = readout
    val s = r.stats
    val tiltStatus = when (tiltBand(r.tiltDeg, config)) {
        TiltBand.NORMAL -> null
        TiltBand.ABOVE_RECOVERY -> TileStatus(
            StatusLevel.WARNING,
            stringResource(R.string.tilt_above_recovery, Formats.plain(config.recoveryTriggerDeg)),
        )
        TiltBand.TIPPED -> TileStatus(StatusLevel.ERROR, stringResource(R.string.tilt_tipped))
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
            PanelHeader(
                title = stringResource(R.string.tel_title),
                caption = if (r.lastDataAgeMs == null) stringResource(R.string.tel_no_stream) else null,
            )
            TileRow {
                InstrumentTile(
                    label = stringResource(R.string.tel_tilt),
                    value = r.tiltDeg?.let(Formats::tilt),
                    unit = stringResource(R.string.unit_degree),
                    large = true,
                    status = tiltStatus,
                    modifier = Modifier.weight(1f),
                ) { TiltGauge(r.tiltDeg, config.recoveryTriggerDeg, config.tipOverDeg) }
                InstrumentTile(
                    label = stringResource(R.string.tel_battery),
                    value = r.batteryPct?.toString(),
                    unit = stringResource(R.string.unit_percent),
                    large = true,
                    modifier = Modifier.weight(1f),
                ) { LevelBar(r.batteryPct?.let { it / 100f }) }
                if (wide) SmallTelemetryTiles(r)
            }
            if (!wide) TileRow { SmallTelemetryTiles(r) }

            PanelHeader(
                title = stringResource(R.string.quality_title),
                caption = null,
                modifier = Modifier.padding(top = 8.dp),
            )
            val lastData = @Composable { m: Modifier ->
                InstrumentTile(
                    label = stringResource(R.string.q_last_data),
                    value = r.lastDataAgeMs?.let(Formats::secondsValue),
                    unit = stringResource(R.string.unit_s_ago),
                    modifier = m,
                )
            }
            val interval = @Composable { m: Modifier ->
                InstrumentTile(
                    label = stringResource(R.string.q_interval),
                    value = s?.meanIntervalMs?.let(Formats::intervalValue),
                    unit = stringResource(R.string.unit_s),
                    modifier = m,
                )
            }
            val gaps = @Composable { m: Modifier ->
                InstrumentTile(stringResource(R.string.q_gaps), s?.gapCount?.toString(), null, modifier = m)
            }
            val lost = @Composable { m: Modifier ->
                InstrumentTile(stringResource(R.string.q_lost), s?.lostLines?.toString(), null, modifier = m)
            }
            val bad = @Composable { m: Modifier ->
                InstrumentTile(stringResource(R.string.q_malformed), s?.malformedLines?.toString(), null, modifier = m)
            }
            if (wide) {
                TileRow {
                    lastData(Modifier.weight(1f)); interval(Modifier.weight(1f))
                    gaps(Modifier.weight(1f)); lost(Modifier.weight(1f)); bad(Modifier.weight(1f))
                }
            } else {
                TileRow { lastData(Modifier.weight(1f)); interval(Modifier.weight(1f)) }
                TileRow { gaps(Modifier.weight(1f)); lost(Modifier.weight(1f)); bad(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RowScope.SmallTelemetryTiles(r: TelemetryReadout) {
    // Robotun satırında ya komut ya da eğim ve pil gerilimi bulunur.
    if (r.command != null) {
        InstrumentTile(
            label = stringResource(R.string.tel_command),
            value = r.command.label(),
            unit = null,
            modifier = Modifier.weight(1f),
        )
    } else {
        InstrumentTile(
            label = stringResource(R.string.tel_battery_mv),
            value = r.batteryMv?.toString(),
            unit = stringResource(R.string.unit_mv_short),
            modifier = Modifier.weight(1f),
        )
    }
    InstrumentTile(
        label = stringResource(R.string.tel_robot_time),
        value = r.robotTimeMs?.let(Formats::uptime),
        unit = null,
        modifier = Modifier.weight(1f),
    )
    InstrumentTile(
        label = stringResource(R.string.tel_seq),
        value = r.seq?.toString(),
        unit = null,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        content = content,
    )
}

/** Grup başlığı: vurgu renginde kısa bir çizgi + başlık; sağda isteğe bağlı sakin not. */
@Composable
private fun PanelHeader(title: String, caption: String?, modifier: Modifier = Modifier) {
    val accent = LocalPanelColors.current.accent
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(
            Modifier
                .size(width = 3.dp, height = 16.dp)
                .background(accent, RoundedCornerShape(2.dp)),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            modifier = Modifier.weight(1f),
        )
        if (caption != null) {
            Text(
                caption,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/**
 * Tek ölçüm kutusu: etiket, değer, birim. Değer, kutunun genişliğine sığacak kadar küçülür
 * (taşma ve kesilme yok). [status] varsa çerçeve o renge döner ve altta ikon + yazı çıkar.
 * [footer] varsa altta ince bir gösterge çizilir.
 */
@Composable
fun InstrumentTile(
    label: String,
    value: String?,
    unit: String?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    status: TileStatus? = null,
    valueMinSize: TextUnit? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val panel = LocalPanelColors.current
    val unknown = stringResource(R.string.value_unknown)
    val device = LocalDeviceName.current
    val spoken = buildString {
        if (device != null) append(device).append(", ")
        append(label).append(": ")
        append(if (value == null) unknown else "$value ${unit.orEmpty()}")
        if (status != null) append(", ").append(status.text)
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val maxSize: TextUnit = if (large) 56.sp else 28.sp
    val minSize: TextUnit = valueMinSize ?: if (large) 32.sp else 18.sp
    val valueHeight: Dp = if (large) 64.dp else 34.dp
    val borderColor = status?.level?.color() ?: panel.tileBorder

    Column(
        modifier = modifier
            .background(status?.level?.containerColor() ?: panel.tile, TileShape)
            .border(if (status != null) 2.dp else 1.dp, borderColor, TileShape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (large) FontWeight.SemiBold else FontWeight.Medium),
            color = if (large) panel.accent else muted,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(valueHeight),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(
                text = value ?: NO_VALUE,
                style = ReadingTextStyles.Value.copy(
                    color = if (value == null) muted.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize, stepSize = 2.sp),
                modifier = Modifier.weight(1f, fill = false),
            )
            if (unit != null) {
                Text(
                    text = unit,
                    style = if (large) ReadingTextStyles.Unit else TextStyle(fontSize = 14.sp, lineHeight = 18.sp),
                    color = muted,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp, bottom = if (large) 8.dp else 4.dp),
                )
            }
        }
        if (status != null) {
            StatusLabel(
                level = status.level,
                text = status.text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                iconSize = 16.dp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (footer != null) {
            Spacer(Modifier.height(8.dp))
            footer()
        }
    }
}

/**
 * Eğim ölçeği: −sınır…+sınır. Bölgeler eşiklerden boyanır: |eğim| < toparlanma eşiği yeşil,
 * eşik ile devrilme sınırı arası amber; uçlarda kırmızı sınır çizgisi. Ortada 0 çizgisi.
 * İşaretçi yalnız değer varken çizilir; sınırın dışı uca yapışır. (Renkler kutudaki durum
 * yazısıyla aynı anlamı taşır; yazı her zaman vardır.)
 */
@Composable
private fun TiltGauge(tiltDeg: Float?, recoveryDeg: Float, limitDeg: Float) {
    val status = LocalStatusColors.current
    val panel = LocalPanelColors.current
    val zero = MaterialTheme.colorScheme.outline
    val marker = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val mid = size.width / 2
        val half = size.width / 2
        val h = 6.dp.toPx()
        val top = (size.height - h) / 2
        val okHalf = half * (recoveryDeg / limitDeg).coerceIn(0f, 1f)
        drawRect(status.warning.copy(alpha = 0.28f), Offset(0f, top), Size(size.width, h))
        drawRect(status.ok.copy(alpha = 0.32f), Offset(mid - okHalf, top), Size(okHalf * 2, h))
        val edge = 2.dp.toPx()
        drawRect(status.error, Offset(0f, 0f), Size(edge, size.height))
        drawRect(status.error, Offset(size.width - edge, 0f), Size(edge, size.height))
        drawLine(zero, Offset(mid, 0f), Offset(mid, size.height), strokeWidth = 1.dp.toPx())
        if (tiltDeg != null) {
            val f = (tiltDeg / limitDeg).coerceIn(-1f, 1f)
            val w = 4.dp.toPx()
            val x = (mid + f * half - w / 2).coerceIn(0f, size.width - w)
            drawRoundRect(marker, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2))
        } else {
            drawRect(panel.tile.copy(alpha = 0.35f), Offset(0f, top), Size(size.width, h))
        }
    }
}

/** Pil doluluk çubuğu, vurgu renginde. Değer yoksa yalnız boş iz. */
@Composable
private fun LevelBar(fraction: Float?) {
    val panel = LocalPanelColors.current
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val h = 6.dp.toPx()
        val top = (size.height - h) / 2
        val r = CornerRadius(h / 2)
        drawRoundRect(panel.accentSoft, Offset(0f, top), Size(size.width, h), r)
        if (fraction != null) {
            drawRoundRect(panel.accent, Offset(0f, top), Size(size.width * fraction.coerceIn(0f, 1f), h), r)
        }
        // %10'luk bölmeler: kutu zemini renginde ince aralıklar.
        for (i in 1..9) {
            val x = size.width * i / 10f
            drawLine(panel.tile, Offset(x, top), Offset(x, top + h), strokeWidth = 1.5.dp.toPx())
        }
    }
}
