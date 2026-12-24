package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.telemetry.DeviceRole
import com.cdtp_project.first.ui.components.DeviceHeader
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.ui.components.spokenName
import com.cdtp_project.first.ui.model.ConnectionProblem
import com.cdtp_project.first.ui.model.ConnectionUiState
import com.cdtp_project.first.ui.model.LinkStatus
import com.cdtp_project.first.ui.model.RobotConnectionUiState
import com.cdtp_project.first.ui.model.RobotDevice
import com.cdtp_project.first.ui.model.RobotSourceKind
import com.cdtp_project.first.ui.model.ScanState
import com.cdtp_project.first.ui.model.SourceKind
import com.cdtp_project.first.ui.model.panelText
import com.cdtp_project.first.ui.model.text
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/** Bir cihaz bölümünün eylemleri. [onConnect] `null` ise bağlanacak cihaz seçilmemiştir. */
class DeviceActions(
    val onSelectDevice: (RobotDevice) -> Unit,
    val onScan: () -> Unit,
    val onConnect: (() -> Unit)?,
    val onDisconnect: () -> Unit,
)

/**
 * Bağlantı (prompt.md bölüm 7.3): alt alta Robot ve Eldiven bölümleri. İkisi bağımsız bağlanır.
 * Sahte veri kaynakları yalnız geliştirici modunda görünür.
 */
@Composable
fun ConnectionScreen(
    robot: RobotConnectionUiState,
    glove: ConnectionUiState,
    developerEnabled: Boolean,
    robotActions: DeviceActions,
    gloveActions: DeviceActions,
    onSelectRobotSource: (RobotSourceKind) -> Unit,
    onSelectGloveSource: (SourceKind) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLiveTelemetry: () -> Unit,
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
        // Aynı anda tek tarama: biri ararken diğerinin arama düğmesi bekler.
        val anyScanning = robot.scan == ScanState.SCANNING || glove.scan == ScanState.SCANNING

        DeviceSection(
            role = DeviceRole.ROBOT,
            link = robot.link,
            lastDataAgeMs = robot.lastDataAgeMs,
            devices = robot.devices.takeIf { robot.source == RobotSourceKind.BLE },
            scan = robot.scan,
            selectedAddress = robot.selectedAddress,
            problem = robot.problem,
            scanEnabled = !anyScanning,
            actions = robotActions,
            onOpenAppSettings = onOpenAppSettings,
        ) {
            val malformed = robot.stats?.malformedLines ?: 0
            if (malformed > 0) {
                StatusStrip(level = StatusLevel.WARNING, text = stringResource(R.string.robot_malformed, malformed))
            }
            if (developerEnabled) {
                SourceChoices(
                    options = RobotSourceKind.entries,
                    selected = robot.source,
                    title = {
                        when (it) {
                            RobotSourceKind.BLE -> R.string.source_robot
                            RobotSourceKind.FAKE_NORMAL -> R.string.source_fake_normal
                            RobotSourceKind.FAKE_GAP -> R.string.source_fake_gap
                        }
                    },
                    onSelect = onSelectRobotSource,
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

        DeviceSection(
            role = DeviceRole.GLOVE,
            link = glove.link,
            lastDataAgeMs = glove.telemetry.lastDataAgeMs,
            devices = glove.devices.takeIf { glove.source == SourceKind.ROBOT_BLUETOOTH },
            scan = glove.scan,
            selectedAddress = glove.selectedAddress,
            problem = glove.problem,
            scanEnabled = !anyScanning,
            actions = gloveActions,
            onOpenAppSettings = onOpenAppSettings,
        ) {
            glove.malformedLine?.let {
                StatusStrip(level = StatusLevel.WARNING, text = stringResource(R.string.connection_malformed, it))
            }
            if (developerEnabled) {
                SourceChoices(
                    options = SourceKind.entries,
                    selected = glove.source,
                    title = { if (it == SourceKind.FAKE) R.string.source_fake else R.string.source_glove },
                    onSelect = onSelectGloveSource,
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        PrimaryAction(stringResource(R.string.action_open_live_telemetry), onClick = onOpenLiveTelemetry)
        TextButton(
            onClick = onOpenTaskSelect,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.action_open_task_select)) }
    }
}

/** @param devices sahte kaynak seçiliyse `null`; cihaz listesi ve arama gösterilmez. */
@Composable
private fun DeviceSection(
    role: DeviceRole,
    link: LinkStatus,
    lastDataAgeMs: Long?,
    devices: List<RobotDevice>?,
    scan: ScanState,
    selectedAddress: String?,
    problem: ConnectionProblem?,
    scanEnabled: Boolean,
    actions: DeviceActions,
    onOpenAppSettings: () -> Unit,
    extra: @Composable ColumnScope.() -> Unit,
) {
    val disconnected = link == LinkStatus.Disconnected
    val device = role.spokenName()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DeviceHeader(role, link.level(AppConfig.protocol.linkGapThresholdMs), link.panelText(lastDataAgeMs))
        extra()
        problem?.let {
            StatusStrip(level = StatusLevel.WARNING, text = it.text())
            if (it == ConnectionProblem.PERMISSION_DENIED) {
                SecondaryAction(stringResource(R.string.action_open_app_settings), onClick = onOpenAppSettings)
            }
        }
        if (devices != null) {
            DeviceList(role, devices, scan, selectedAddress, disconnected, actions.onSelectDevice)
            if (disconnected) {
                SecondaryAction(
                    text = stringResource(
                        when {
                            scan == ScanState.SCANNING -> R.string.action_scanning
                            role == DeviceRole.ROBOT -> R.string.action_scan
                            else -> R.string.action_scan_glove
                        },
                    ),
                    onClick = actions.onScan,
                    enabled = scanEnabled,
                )
            }
        }
        if (disconnected) {
            PrimaryAction(
                text = stringResource(R.string.action_connect),
                onClick = { actions.onConnect?.invoke() },
                enabled = actions.onConnect != null,
                spoken = "$device: ${stringResource(R.string.action_connect)}",
            )
        } else {
            SecondaryAction(
                text = stringResource(R.string.action_disconnect),
                onClick = actions.onDisconnect,
                spoken = "$device: ${stringResource(R.string.action_disconnect)}",
            )
        }
    }
}

@Composable
private fun DeviceList(
    role: DeviceRole,
    devices: List<RobotDevice>,
    scan: ScanState,
    selectedAddress: String?,
    enabled: Boolean,
    onSelect: (RobotDevice) -> Unit,
) {
    if (devices.isEmpty()) {
        val robot = role == DeviceRole.ROBOT
        PlaceholderNote(
            stringResource(
                when (scan) {
                    ScanState.NOT_STARTED ->
                        if (robot) R.string.connection_scan_hint else R.string.connection_scan_hint_glove
                    ScanState.SCANNING -> R.string.connection_scanning
                    ScanState.FINISHED ->
                        if (robot) R.string.connection_devices_empty else R.string.connection_devices_empty_glove
                },
            ),
        )
        return
    }
    Column(Modifier.selectableGroup()) {
        // Son kullanılan cihaz üstte, ardından türü kesin bilinenler.
        devices.sortedWith(
            compareByDescending<RobotDevice> { it.lastUsed }.thenByDescending { it.isRobot },
        ).forEachIndexed { i, d ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ChoiceRow(
                selected = selectedAddress == d.address,
                title = d.label,
                subtitle = d.address,
                trailing = if (d.lastUsed) stringResource(R.string.connection_last_used) else null,
                enabled = enabled,
                onClick = { onSelect(d) },
            )
        }
    }
}

@Composable
private fun <T> SourceChoices(options: List<T>, selected: T, title: (T) -> Int, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        SectionLabel(stringResource(R.string.connection_source))
        options.forEach { ChoiceRow(it == selected, stringResource(title(it)), onClick = { onSelect(it) }) }
    }
}

@Composable
private fun SecondaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true, spoken: String = text) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = spoken },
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

private val previewActions = DeviceActions({}, {}, {}, {})

@Preview(name = "İkisi bağlı · geliştirici", widthDp = 384, heightDp = 1500)
@Composable
private fun ConnectionPreview() = CdtpTheme {
    ConnectionScreen(
        SampleStates.robotConnection, SampleStates.connection, true,
        previewActions, previewActions, {}, {}, {}, {}, {}, {}, {},
    )
}

@Preview(name = "Bağlı değil · koyu", widthDp = 384, heightDp = 1000, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ConnectionEmptyPreview() = CdtpTheme(darkTheme = true) {
    ConnectionScreen(
        RobotConnectionUiState(), SampleStates.connectionEmpty, false,
        previewActions, previewActions, {}, {}, {}, {}, {}, {}, {},
    )
}
