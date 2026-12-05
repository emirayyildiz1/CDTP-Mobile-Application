package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.annotation.DrawableRes
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.KeyValueRow
import com.cdtp_project.first.ui.components.NO_VALUE
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLabel
import com.cdtp_project.first.ui.components.color
import com.cdtp_project.first.ui.components.containerColor
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.CriterionRow
import com.cdtp_project.first.ui.model.ResultUiState
import com.cdtp_project.first.ui.model.label
import com.cdtp_project.first.ui.model.level
import com.cdtp_project.first.ui.model.title
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.ReadingTextStyles

private val VerdictStyle = TextStyle(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

/**
 * Sonuç (bölüm 9): büyük GEÇTİ/KALDI, ölçüt tablosu, telemetri özeti, not alanı.
 * Karar salt okunurdur; ekranda kararı değiştiren hiçbir denetim yoktur.
 * [state] `null` ise henüz değerlendirilmiş test yoktur.
 */
@Composable
fun ResultScreen(
    state: ResultUiState?,
    onNewTest: () -> Unit,
    onShareReport: (() -> Unit)? = null,
    onAddNote: ((String) -> Unit)? = null,
    /** PDF raporu telefonun PDF uygulamasında açar. */
    onViewReport: (() -> Unit)? = null,
) {
    ScreenScaffold(title = stringResource(R.string.screen_result)) {
        if (state == null) {
            PlaceholderNote(stringResource(R.string.result_none))
            PrimaryAction(stringResource(R.string.action_new_test), onClick = onNewTest)
            return@ScreenScaffold
        }

        // Karar.
        Column(
            Modifier
                .fillMaxWidth()
                .background(state.verdict.level.containerColor(), MaterialTheme.shapes.medium)
                .border(2.dp, state.verdict.level.color(), MaterialTheme.shapes.medium)
                .padding(16.dp)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            Text(state.task.title(), style = MaterialTheme.typography.titleLarge)
            StatusLabel(
                level = state.verdict.level,
                text = state.verdict.label(),
                style = VerdictStyle,
                iconSize = 48.dp,
            )
            Text(
                text = stringResource(R.string.result_duration, Formats.seconds(state.durationMs)),
                style = ReadingTextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Rapor: kararın hemen altında, belirgin.
        if (onViewReport != null) ReportButton(R.drawable.ic_report, stringResource(R.string.action_view_report), onViewReport)
        ReportButton(R.drawable.ic_share, stringResource(R.string.action_share_report), onShareReport)

        // Ölçüt tablosu: ölçüt · ölçülen · eşik · durum.
        SectionLabel(stringResource(R.string.result_criteria))
        Column {
            CriteriaHeader()
            HorizontalDivider()
            state.criteria.forEach {
                CriteriaLine(it)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Telemetri özeti.
        SectionLabel(stringResource(R.string.result_telemetry))
        Column {
            val s = state.stats
            KeyValueRow(stringResource(R.string.result_gaps), s.gapCount.toString())
            KeyValueRow(stringResource(R.string.result_longest_gap), Formats.seconds(s.longestGapMs))
            KeyValueRow(stringResource(R.string.result_lost_lines), s.lostLines.toString())
            KeyValueRow(stringResource(R.string.result_malformed_lines), s.malformedLines.toString())
            KeyValueRow(
                stringResource(R.string.result_mean_interval),
                s.meanIntervalMs?.let { Formats.intervalValue(it) + " s" } ?: NO_VALUE,
            )
            KeyValueRow(
                stringResource(R.string.result_battery),
                "${state.batteryStartPct?.let { "$it %" } ?: NO_VALUE} → ${state.batteryEndPct?.let { "$it %" } ?: NO_VALUE}",
            )
            KeyValueRow(
                stringResource(R.string.result_max_tilt),
                state.maxAbsTiltDeg?.let { Formats.tilt(it) + "°" } ?: NO_VALUE,
            )
        }

        // Not: ayrı olay olarak kayda girer, kararı etkilemez.
        var note by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.result_note_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        OutlinedButton(
            onClick = { onAddNote?.invoke(note.trim()); note = "" },
            enabled = onAddNote != null && note.isNotBlank(),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.action_add_note)) }

        PrimaryAction(stringResource(R.string.action_new_test), onClick = onNewTest)
    }
}

@Composable
private fun ReportButton(@DrawableRes icon: Int, text: String, onClick: (() -> Unit)?) {
    FilledTonalButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
    }
}

private val ColWeights = floatArrayOf(1.1f, 1f, 1f, 1.2f)

@Composable
private fun CriteriaHeader() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        listOf(
            R.string.result_col_criterion,
            R.string.result_col_measured,
            R.string.result_col_threshold,
            R.string.result_col_status,
        ).forEachIndexed { i, res ->
            Text(
                text = stringResource(res),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(ColWeights[i]),
            )
        }
    }
}

@Composable
private fun CriteriaLine(row: CriterionRow) {
    val status = row.status.label()
    val thresholdLabel = stringResource(R.string.result_col_threshold)
    val spoken = "${row.name}: ${row.measured}, $thresholdLabel ${row.threshold}, $status"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(row.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(ColWeights[0]))
        Text(row.measured, style = ReadingTextStyles.Small, modifier = Modifier.weight(ColWeights[1]))
        Text(
            row.threshold,
            style = ReadingTextStyles.Small,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(ColWeights[2]),
        )
        StatusLabel(
            level = row.status.level,
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            iconSize = 18.dp,
            textColor = row.status.level.color(),
            modifier = Modifier.weight(ColWeights[3]),
        )
    }
}

@Preview(name = "Geçti", widthDp = 400, heightDp = 1100)
@Composable
private fun ResultPassedPreview() = CdtpTheme { ResultScreen(SampleStates.resultPassed, {}, {}, {}) }

@Preview(name = "Kaldı · ölçülemedi · koyu", widthDp = 400, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ResultFailedPreview() = CdtpTheme(darkTheme = true) { ResultScreen(SampleStates.resultFailed, {}, {}, {}) }
