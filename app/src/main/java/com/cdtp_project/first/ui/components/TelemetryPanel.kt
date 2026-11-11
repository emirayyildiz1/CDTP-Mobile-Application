package com.cdtp_project.first.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.TelemetryReadout
import com.cdtp_project.first.ui.theme.ReadingTextStyles
import kotlin.math.abs

/*
 * Ana ekrandaki telemetri paneli. Ölçüm cihazı ön paneli gibi: ince çerçeveli düz kutular,
 * gölge ve renk yok; büyük tabular değerler, sakin etiketler, birimler her zaman yazılı.
 * Renk yalnız durum şeridinde kullanılır.
 */

private val TileShape = RoundedCornerShape(8.dp)
private val Gap = 8.dp

/**
 * İki grup: robottan gelen telemetri alanları ve bağlantı kalitesi. Değer yoksa "--".
 */
@Composable
fun TelemetryPanel(readout: TelemetryReadout, modifier: Modifier = Modifier) {
    val r = readout
    val s = r.stats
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
                    modifier = Modifier.weight(1f),
                ) { TiltGauge(r.tiltDeg, AppConfig.evaluation.tipOverDeg) }
                InstrumentTile(
                    label = stringResource(R.string.tel_battery),
                    value = r.batteryPct?.toString(),
                    unit = stringResource(R.string.unit_percent),
                    large = true,
                    modifier = Modifier.weight(1f),
                ) { LevelBar(r.batteryPct?.let { it / 100f }) }
                if (wide) {
                    SmallTelemetryTiles(r)
                }
            }
            if (!wide) {
                TileRow { SmallTelemetryTiles(r) }
            }

            PanelHeader(title = stringResource(R.string.quality_title), caption = null, modifier = Modifier.padding(top = 8.dp))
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
            val counters = @Composable { m: Modifier ->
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
                    counters(Modifier.weight(1f)); lost(Modifier.weight(1f)); bad(Modifier.weight(1f))
                }
            } else {
                TileRow { lastData(Modifier.weight(1f)); interval(Modifier.weight(1f)) }
                TileRow { counters(Modifier.weight(1f)); lost(Modifier.weight(1f)); bad(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SmallTelemetryTiles(r: TelemetryReadout) {
    InstrumentTile(
        label = stringResource(R.string.tel_battery_mv),
        value = r.batteryMv?.toString(),
        unit = stringResource(R.string.unit_mv_short),
        modifier = Modifier.weight(1f),
    )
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
private fun TileRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        content = content,
    )
}

@Composable
private fun PanelHeader(title: String, caption: String?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (caption != null) {
            Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Tek ölçüm kutusu: etiket, değer, birim. Değer, kutunun genişliğine sığacak kadar küçülür
 * (taşma ve kesilme yok). [footer] varsa altta ince bir gösterge çizilir.
 */
@Composable
fun InstrumentTile(
    label: String,
    value: String?,
    unit: String?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
) {
    val unknown = stringResource(R.string.value_unknown)
    val spoken = if (value == null) "$label: $unknown" else "$label: $value ${unit.orEmpty()}"
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val maxSize: TextUnit = if (large) 56.sp else 28.sp
    val minSize: TextUnit = if (large) 32.sp else 18.sp
    val valueHeight: Dp = if (large) 64.dp else 34.dp

    Column(
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, TileShape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = muted, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(valueHeight),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(
                text = value ?: NO_VALUE,
                style = ReadingTextStyles.Value.copy(
                    color = if (value == null) muted else MaterialTheme.colorScheme.onSurface,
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
        if (footer != null) {
            Spacer(Modifier.height(8.dp))
            footer()
        }
    }
}

/**
 * Eğim göstergesi: −sınır…+sınır aralığında ince yatay ölçek, ortada 0 çizgisi, uçlarda devrilme
 * sınırı. İşaretçi yalnız değer varken çizilir; sınırın dışı uca yapışır.
 */
@Composable
private fun TiltGauge(tiltDeg: Float?, limitDeg: Float) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val tick = MaterialTheme.colorScheme.outline
    val marker = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
        listOf(0f, size.width / 2, size.width).forEach { x ->
            drawLine(tick, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        if (tiltDeg != null) {
            val f = (tiltDeg / limitDeg).coerceIn(-1f, 1f)
            val x = size.width / 2 + f * size.width / 2
            val w = 4.dp.toPx()
            drawRect(marker, topLeft = Offset((x - w / 2).coerceIn(0f, size.width - w), 0f), size = Size(w, size.height))
        }
    }
}

/** Doluluk çubuğu (pil). Değer yoksa yalnız boş iz. */
@Composable
private fun LevelBar(fraction: Float?) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val fill = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val h = 4.dp.toPx()
        val top = (size.height - h) / 2
        drawRect(track, topLeft = Offset(0f, top), size = Size(size.width, h))
        if (fraction != null) {
            drawRect(fill, topLeft = Offset(0f, top), size = Size(size.width * abs(fraction).coerceIn(0f, 1f), h))
        }
    }
}
