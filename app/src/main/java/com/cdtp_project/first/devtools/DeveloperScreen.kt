package com.cdtp_project.first.devtools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.KeyValueRow
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.model.configRows
import com.cdtp_project.first.ui.theme.CdtpTheme

/**
 * Geliştirici ekranı (bölüm 9). Şimdilik yapılandırma değerlerinin salt okunur listesi;
 * sahte senaryo seçimi, ham satır günlüğü ve LinkMonitor istatistikleri sonraki adımlarda eklenir.
 */
@Composable
fun DeveloperScreen(
    onBack: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_developer),
        onBack = onBack,
    ) {
        PlaceholderNote(stringResource(R.string.placeholder_developer))
        Text(
            text = stringResource(R.string.dev_readonly_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConfigSection(stringResource(R.string.dev_robot_protocol), configRows(AppConfig.robotBle))
        ConfigSection(stringResource(R.string.dev_protocol), configRows(AppConfig.protocol))
        ConfigSection(stringResource(R.string.dev_evaluation), configRows(AppConfig.evaluation))
    }
}

@Composable
private fun ConfigSection(title: String, rows: List<Pair<String, String>>) {
    SectionLabel(title)
    Column {
        rows.forEach { (k, v) -> KeyValueRow(k, v, Modifier.fillMaxWidth()) }
    }
}

@Preview(widthDp = 400, heightDp = 1200)
@Composable
private fun DeveloperPreview() = CdtpTheme { DeveloperScreen {} }
