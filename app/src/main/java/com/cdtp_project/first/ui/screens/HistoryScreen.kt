package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.StatusLabel
import com.cdtp_project.first.ui.model.HistoryRow
import com.cdtp_project.first.ui.model.label
import com.cdtp_project.first.ui.model.level
import com.cdtp_project.first.ui.model.title
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/** Geçmiş (bölüm 9): salt okunur oturum listesi. Silme ve düzenleme yoktur. */
@Composable
fun HistoryScreen(
    rows: List<HistoryRow>,
    onBack: () -> Unit,
    onOpen: ((HistoryRow) -> Unit)? = null,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_history),
        onBack = onBack,
    ) {
        if (rows.isEmpty()) {
            PlaceholderNote(stringResource(R.string.history_empty))
            return@ScreenScaffold
        }
        Column {
            rows.forEach { row ->
                HistoryLine(row, onOpen)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun HistoryLine(row: HistoryRow, onOpen: ((HistoryRow) -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .then(if (onOpen != null) Modifier.clickable { onOpen(row) } else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.task.title(), style = MaterialTheme.typography.titleMedium)
            Text(
                row.dateText,
                style = ReadingTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusLabel(
                level = row.integrity.level,
                text = row.integrity.label(),
                style = MaterialTheme.typography.bodyMedium,
                iconSize = 16.dp,
            )
        }
        StatusLabel(
            level = row.verdict.level,
            text = row.verdict.label(),
            style = MaterialTheme.typography.titleLarge,
            iconSize = 24.dp,
        )
    }
}

@Preview(name = "Liste", widthDp = 400, heightDp = 600)
@Composable
private fun HistoryPreview() = CdtpTheme { HistoryScreen(SampleStates.history, {}, {}) }

@Preview(name = "Boş · koyu", widthDp = 400, heightDp = 400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryEmptyPreview() = CdtpTheme(darkTheme = true) { HistoryScreen(emptyList(), {}) }
