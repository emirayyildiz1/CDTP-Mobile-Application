package com.cdtp_project.first.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.theme.LocalPanelColors
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/** Değer bilinmiyorsa gösterilen işaret. */
const val NO_VALUE = "--"

/**
 * Ölçüm cihazı okuması: küçük etiket, büyük tabular değer, birim. Değer yoksa "—" ve birim
 * gizlenir. [supporting] varsa altında küçük ek satır (ör. mV veya "Toparlanma") gösterilir.
 */
@Composable
fun ReadingTile(
    label: String,
    value: String?,
    unit: String?,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = ReadingTextStyles.Value,
    supporting: (@Composable () -> Unit)? = null,
) {
    val unknown = stringResource(R.string.value_unknown)
    val spoken = if (value == null) "$label: $unknown" else "$label: $value ${unit.orEmpty()}"
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value ?: NO_VALUE,
                style = valueStyle,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (value != null && unit != null) {
                Text(
                    text = unit,
                    style = ReadingTextStyles.Unit,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
            }
        }
        supporting?.invoke()
    }
}

/** Değeri sayı olmayan okuma (hareket durumu, yön). Metin uzun olabileceği için daha küçük. */
@Composable
fun WordReadingTile(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    val spoken = "$label: ${value ?: stringResource(R.string.value_unknown)}"
    Column(modifier = modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value ?: NO_VALUE,
            style = if (muted) MaterialTheme.typography.titleLarge else ReadingTextStyles.Word,
            color = if (muted || value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )
    }
}

/** Etiket–değer satırı (özet tabloları için). */
@Composable
fun KeyValueRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = ReadingTextStyles.Small)
    }
}

/** Bölüm başlığı: küçük, sakin. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = LocalPanelColors.current.accent,
        modifier = modifier.padding(top = 8.dp),
    )
}
