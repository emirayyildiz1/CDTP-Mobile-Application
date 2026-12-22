package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.ui.components.TelemetryPanel
import com.cdtp_project.first.ui.model.ConnectionUiState
import com.cdtp_project.first.ui.model.ConnectionProblem
import com.cdtp_project.first.ui.model.LinkStatus
import com.cdtp_project.first.ui.model.RobotDevice
import com.cdtp_project.first.ui.model.ScanState
import com.cdtp_project.first.ui.model.SourceKind
import com.cdtp_project.first.ui.model.text
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.ReadingTextStyles
import com.cdtp_project.first.AppConfig

/**
 * Bağlantı (bölüm 9): durum satırı, veri kaynağı (sahte veri yalnız geliştirici modunda),
 * BLE taramasında bulunan cihazlar (son kullanılan üstte), Bağlan / Bağlantıyı kes.
 */
@Composable
fun ConnectionScreen(
    state: ConnectionUiState,
    developerEnabled: Boolean,
    onSelectSource: (SourceKind) -> Unit,
    onSelectDevice: (RobotDevice) -> Unit,
    onScan: () -> Unit,
    onConnect: (() -> Unit)?,
    onDisconnect: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenTaskSelect: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ScreenScaffold(
        title = stringResource(R.string.screen_connection),
        actions = {
            TextButton(onClick = onOpenHistory) { Text(stringResource(R.string.screen_history)) }
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.screen_settings)) }
        },
    ) {
        val gap = AppConfig.protocol.linkGapThresholdMs
        StatusStrip(level = state.link.level(gap), text = state.link.text(gap))
        state.malformedLine?.let {
            StatusStrip(level = StatusLevel.WARNING, text = stringResource(R.string.connection_malformed, it))
        }
        TelemetryPanel(state.telemetry)

        if (developerEnabled) {
            SectionLabel(stringResource(R.string.connection_source))
            Column(Modifier.selectableGroup()) {
                SourceKind.entries.forEach { kind ->
                    ChoiceRow(
                        selected = state.source == kind,
                        title = stringResource(if (kind == SourceKind.ROBOT_BLUETOOTH) R.string.source_robot else R.string.source_fake),
                        onClick = { onSelectSource(kind) },
                    )
                }
            }
        }

        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        if (state.source == SourceKind.ROBOT_BLUETOOTH) {
            RobotList(state, onSelectDevice, onScan, onOpenAppSettings)
        }

        val connected = state.link !is LinkStatus.Disconnected
        if (connected) {
            OutlinedButton(
                onClick = onDisconnect,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.action_disconnect), style = MaterialTheme.typography.titleMedium) }
            PrimaryAction(stringResource(R.string.action_open_task_select), onClick = onOpenTaskSelect)
        } else {
            PrimaryAction(
                text = stringResource(R.string.action_connect),
                onClick = { onConnect?.invoke() },
                enabled = onConnect != null,
            )
            TextButton(
                onClick = onOpenTaskSelect,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_open_task_select)) }
        }
    }
}

@Composable
private fun RobotList(
    state: ConnectionUiState,
    onSelectDevice: (RobotDevice) -> Unit,
    onScan: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    SectionLabel(stringResource(R.string.connection_devices))
    state.problem?.let { problem ->
        StatusStrip(level = StatusLevel.WARNING, text = problem.text())
        if (problem == ConnectionProblem.PERMISSION_DENIED) {
            SecondaryAction(stringResource(R.string.action_open_app_settings), onClick = onOpenAppSettings)
        }
    }
    if (state.devices.isEmpty()) {
        PlaceholderNote(
            stringResource(
                when (state.scan) {
                    ScanState.NOT_STARTED -> R.string.connection_scan_hint
                    ScanState.SCANNING -> R.string.connection_scanning
                    ScanState.FINISHED -> R.string.connection_devices_empty
                },
            ),
        )
    } else {
        Column(Modifier.selectableGroup()) {
            // Son kullanılan cihaz üstte, ardından robot olduğu bilinenler.
            state.devices.sortedWith(
                compareByDescending<RobotDevice> { it.lastUsed }.thenByDescending { it.isRobot },
            ).forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChoiceRow(
                    selected = state.selectedAddress == d.address,
                    title = d.label,
                    subtitle = d.address,
                    trailing = if (d.lastUsed) stringResource(R.string.connection_last_used) else null,
                    enabled = state.link is LinkStatus.Disconnected,
                    onClick = { onSelectDevice(d) },
                )
            }
        }
    }
    if (state.link is LinkStatus.Disconnected) {
        val scanning = state.scan == ScanState.SCANNING
        SecondaryAction(
            text = stringResource(if (scanning) R.string.action_scanning else R.string.action_scan),
            onClick = onScan,
            enabled = !scanning,
        )
    }
}

@Composable
private fun SecondaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(text) }
}

@Composable
private fun ChoiceRow(
    selected: Boolean,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = enabled, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = ReadingTextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Preview(name = "Bağlı", widthDp = 384, heightDp = 1300)
@Composable
private fun ConnectionPreview() = CdtpTheme {
    ConnectionScreen(SampleStates.connection, true, {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Akış yok · koyu", widthDp = 384, heightDp = 1200, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ConnectionEmptyPreview() = CdtpTheme(darkTheme = true) {
    ConnectionScreen(SampleStates.connectionEmpty, false, {}, {}, {}, null, {}, {}, {}, {}, {})
}

@Preview(name = "Bağlı · yatay", widthDp = 840, heightDp = 400)
@Composable
private fun ConnectionLandscapePreview() = CdtpTheme {
    ConnectionScreen(SampleStates.connection, false, {}, {}, {}, {}, {}, {}, {}, {}, {})
}
