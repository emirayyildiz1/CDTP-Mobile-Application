package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.telemetry.DeviceRole
import com.cdtp_project.first.ui.components.DeviceHeader
import com.cdtp_project.first.ui.components.InstrumentTile
import com.cdtp_project.first.ui.components.LocalDeviceName
import com.cdtp_project.first.ui.components.PlaceholderNote
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.ui.components.TelemetryPanel
import com.cdtp_project.first.ui.components.spokenName
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.GlovePanelState
import com.cdtp_project.first.ui.model.LinkStatus
import com.cdtp_project.first.ui.model.LiveTelemetryUiState
import com.cdtp_project.first.ui.model.RobotPanelState
import com.cdtp_project.first.ui.model.panelText
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.LocalPanelColors
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/**
 * Ortak canlı telemetri (prompt.md bölüm 7.4). Yatayda ROBOT solda, ELDİVEN sağda; dikeyde alt alta.
 * Bir cihazın bağlı olmaması veya kopması yalnız kendi panelini etkiler.
 */
@Composable
fun LiveTelemetryScreen(
    state: LiveTelemetryUiState,
    onBack: () -> Unit,
    onOpenConnection: () -> Unit,
) {
    val view = LocalView.current
    DisposableEffect(view) {
        // Pencereye FLAG_KEEP_SCREEN_ON uygular; ekrandan çıkınca kalkar.
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    ScreenScaffold(title = stringResource(R.string.screen_live_telemetry), onBack = onBack) {
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RobotPanel(state.robot, onOpenConnection, Modifier.weight(1f))
                GlovePanel(state.glove, onOpenConnection, Modifier.weight(1f))
            }
        } else {
            RobotPanel(state.robot, onOpenConnection)
            GlovePanel(state.glove, onOpenConnection)
        }
    }
}

@Composable
private fun RobotPanel(state: RobotPanelState, onOpenConnection: () -> Unit, modifier: Modifier = Modifier) {
    DevicePanel(DeviceRole.ROBOT, state.link, state.lastDataAgeMs, onOpenConnection, modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InstrumentTile(
                label = stringResource(R.string.robot_charge),
                value = state.batteryPct?.toString(),
                unit = stringResource(R.string.unit_percent),
                large = true,
                modifier = Modifier.weight(1f),
            )
            InstrumentTile(
                label = stringResource(R.string.live_tilt),
                value = state.tiltDeg?.let(Formats::tilt),
                unit = stringResource(R.string.unit_degree),
                large = true,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = stringResource(R.string.robot_gaps, state.gapCount, Formats.seconds(state.longestGapMs)),
            style = ReadingTextStyles.Small,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GlovePanel(state: GlovePanelState, onOpenConnection: () -> Unit, modifier: Modifier = Modifier) {
    DevicePanel(DeviceRole.GLOVE, state.link, state.lastDataAgeMs, onOpenConnection, modifier) {
        state.malformedLine?.let {
            StatusStrip(level = StatusLevel.WARNING, text = stringResource(R.string.connection_malformed, it))
        }
        TelemetryPanel(state.telemetry)
    }
}

@Composable
private fun DevicePanel(
    role: DeviceRole,
    link: LinkStatus,
    lastDataAgeMs: Long?,
    onOpenConnection: () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, LocalPanelColors.current.tileBorder, shape),
    ) {
        DeviceHeader(role, link.level(AppConfig.protocol.linkGapThresholdMs), link.panelText(lastDataAgeMs))
        CompositionLocalProvider(LocalDeviceName provides role.spokenName()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (link == LinkStatus.Disconnected) {
                    PlaceholderNote(
                        stringResource(
                            if (role == DeviceRole.ROBOT) R.string.robot_not_connected else R.string.glove_not_connected,
                        ),
                    )
                    OutlinedButton(
                        onClick = onOpenConnection,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_open_connection)) }
                } else {
                    content()
                }
            }
        }
    }
}

@Preview(name = "İkisi bağlı · yatay", device = "spec:width=800dp,height=360dp,orientation=landscape")
@Composable
private fun BothLandscape() = CdtpTheme { LiveTelemetryScreen(SampleStates.liveTelemetry, {}, {}) }

@Preview(name = "İkisi bağlı · dikey · koyu", widthDp = 400, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BothPortraitDark() = CdtpTheme(darkTheme = true) { LiveTelemetryScreen(SampleStates.liveTelemetry, {}, {}) }

@Preview(name = "Robot koptu, eldiven yok · dikey", widthDp = 400, heightDp = 860)
@Composable
private fun RobotGap() = CdtpTheme { LiveTelemetryScreen(SampleStates.liveTelemetryRobotGap, {}, {}) }
