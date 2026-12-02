package com.cdtp_project.first.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.theme.LocalStatusColors

/**
 * Anlamsal durum. Renk yalnız bunun için kullanılır ve hiçbir zaman tek başına anlam taşımaz:
 * her durum ikon ve yazıyla birlikte gösterilir (prompt.txt bölüm 9).
 */
enum class StatusLevel { OK, WARNING, ERROR, UNKNOWN, NEUTRAL }

@Composable
fun StatusLevel.color(): Color {
    val s = LocalStatusColors.current
    return when (this) {
        StatusLevel.OK -> s.ok
        StatusLevel.WARNING -> s.warning
        StatusLevel.ERROR -> s.error
        StatusLevel.UNKNOWN, StatusLevel.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun StatusLevel.icon(): Int = when (this) {
    StatusLevel.OK -> R.drawable.ic_status_ok
    StatusLevel.WARNING -> R.drawable.ic_status_warning
    StatusLevel.ERROR -> R.drawable.ic_status_error
    StatusLevel.UNKNOWN -> R.drawable.ic_status_unknown
    StatusLevel.NEUTRAL -> R.drawable.ic_status_neutral
}

/** İkon + yazı; ikon dekoratiftir, anlam yazıdadır (TalkBack yazıyı okur). */
@Composable
fun StatusLabel(
    level: StatusLevel,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    iconSize: Dp = 20.dp,
    textColor: Color = level.color(),
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(level.icon()),
            contentDescription = null,
            tint = level.color(),
            modifier = Modifier.size(iconSize),
        )
        Text(text = text, style = style, color = textColor)
    }
}

/** Durum zemini: şerit ve karar bandı için. Nötr durumda sakin bir yüzey tonu. */
@Composable
fun StatusLevel.containerColor(): Color {
    val s = LocalStatusColors.current
    return when (this) {
        StatusLevel.OK -> s.okContainer
        StatusLevel.WARNING -> s.warningContainer
        StatusLevel.ERROR -> s.errorContainer
        StatusLevel.UNKNOWN, StatusLevel.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
}

/**
 * Ekranın üstündeki durum şeridi: durumun renginde dolu bir bant, solda ikon, yazı durum renginde.
 * Kopma anında yalnız şerit kırmızıya döner; ekranın geri kalanı bağırmaz (bölüm 9).
 */
@Composable
fun StatusStrip(
    level: StatusLevel,
    text: String,
    modifier: Modifier = Modifier,
) {
    val emphasised = level == StatusLevel.OK || level == StatusLevel.WARNING || level == StatusLevel.ERROR
    StatusLabel(
        level = level,
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        textColor = if (emphasised) level.color() else MaterialTheme.colorScheme.onSurface,
        iconSize = 22.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(level.containerColor(), MaterialTheme.shapes.small)
            .then(
                if (level == StatusLevel.ERROR) Modifier.border(2.dp, level.color(), MaterialTheme.shapes.small)
                else Modifier,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clearAndSetSemantics {
                contentDescription = text
                liveRegion = LiveRegionMode.Polite
            },
    )
}
