package com.cdtp_project.first.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.InstrumentTile
import com.cdtp_project.first.ui.components.TileStatus
import com.cdtp_project.first.ui.components.StatusLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.ui.format.Formats
import com.cdtp_project.first.ui.model.LiveUiState
import com.cdtp_project.first.ui.model.TiltBand
import com.cdtp_project.first.ui.model.tiltBand
import com.cdtp_project.first.ui.model.label
import com.cdtp_project.first.ui.model.text
import com.cdtp_project.first.ui.model.title
import com.cdtp_project.first.ui.preview.SampleStates
import com.cdtp_project.first.ui.theme.CdtpTheme
import com.cdtp_project.first.ui.theme.LocalPanelColors
import com.cdtp_project.first.ui.theme.ReadingTextStyles

/**
 * Canlı izleme (bölüm 9). Yatay için tasarlanır: solda ileride kamera önizlemesi gelecek alan ve
 * "Testi Bitir", sağda ölçümler. Dikeyde ölçümler üstte, kamera alanı altta.
 * Telefon 1–2 m uzakta durduğu için okumalar büyük ve tabular rakamlıdır.
 */
@Composable
fun LiveScreen(
    state: LiveUiState,
    onFinishTest: () -> Unit,
    /** Görüntü işleme modülünün kamera önizlemesi; yoksa yer tutucu gösterilir. */
    cameraContent: (@Composable (Modifier) -> Unit)? = null,
) {
    var confirmFinish by rememberSaveable { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp),
        ) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CameraArea(state, Modifier.weight(1f).fillMaxWidth(), cameraContent)
                        PrimaryAction(stringResource(R.string.action_finish_test), onClick = { confirmFinish = true })
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Measurements(state, compact = true)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Measurements(state, compact = false)
                    PrimaryAction(stringResource(R.string.action_finish_test), onClick = { confirmFinish = true })
                    CameraArea(state, Modifier.fillMaxWidth().aspectRatio(4f / 3f), cameraContent)
                }
            }
        }
    }

    if (confirmFinish) {
        // Yanlışlıkla basmaya karşı ikinci onay (bölüm 9).
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.live_finish_title)) },
            text = { Text(stringResource(R.string.live_finish_body)) },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; onFinishTest() }) {
                    Text(stringResource(R.string.live_finish_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) {
                    Text(stringResource(R.string.live_finish_cancel))
                }
            },
        )
    }
}

@Composable
private fun Measurements(state: LiveUiState, compact: Boolean) {
    val gap = AppConfig.protocol.linkGapThresholdMs
    val timerStyle = if (compact) ReadingTextStyles.TimerCompact else ReadingTextStyles.Timer

    // Üst şerit: görev adı + bağlantı durumu ve son veri yaşı.
    Text(
        text = state.task?.title() ?: stringResource(R.string.live_no_task),
        style = MaterialTheme.typography.titleLarge,
    )
    StatusStrip(level = state.link.level(gap), text = state.link.text(gap))

    // Büyük sayaç.
    val timer = Formats.timer(state.elapsedMs)
    val timerLabel = stringResource(R.string.live_timer)
    Text(
        text = timer,
        style = timerStyle,
        color = LocalPanelColors.current.accent,
        modifier = Modifier.semantics { contentDescription = "$timerLabel $timer" },
    )

    // Büyük okumalar: Pil, Eğim, Hareket, Yön.
    val cfg = AppConfig.evaluation
    val tiltStatus = when {
        state.recovering -> TileStatus(StatusLevel.WARNING, stringResource(R.string.live_recovering))
        tiltBand(state.tiltDeg, cfg) == TiltBand.TIPPED -> TileStatus(StatusLevel.ERROR, stringResource(R.string.tilt_tipped))
        else -> null
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        InstrumentTile(
            label = stringResource(R.string.live_battery),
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
            status = tiltStatus,
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        val noCamera = stringResource(R.string.live_camera_disconnected)
        InstrumentTile(
            label = stringResource(R.string.live_motion),
            value = if (state.cameraConnected) state.motion?.label() else noCamera,
            unit = null,
            valueMinSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        InstrumentTile(
            label = stringResource(R.string.live_direction),
            value = if (state.cameraConnected) state.direction?.label() else noCamera,
            unit = null,
            valueMinSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
    }

    // Küçük satır: kopma sayısı, en uzun kopma, kayıp satır.
    SmallMuted(
        stringResource(
            R.string.live_stats,
            state.stats.gapCount,
            Formats.seconds(state.stats.longestGapMs),
            state.stats.lostLines,
        ),
    )
}

/** Kamera önizlemesi için ayrılan alan. Görüntü işleme modülü bağlıysa önizleme burada gösterilir. */
@Composable
private fun CameraArea(state: LiveUiState, modifier: Modifier, cameraContent: (@Composable (Modifier) -> Unit)? = null) {
    if (cameraContent != null) {
        cameraContent(modifier)
        return
    }
    Box(
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.live_camera_area),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!state.cameraConnected) {
                StatusLabel(
                    level = StatusLevel.NEUTRAL,
                    text = stringResource(R.string.live_camera_disconnected),
                    style = MaterialTheme.typography.bodyLarge,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SmallMuted(text: String, style: TextStyle = ReadingTextStyles.Small) {
    Text(text = text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// --- Önizlemeler (Android Studio). Örnek durumlar yalnız önizleme içindir. ---

@Preview(name = "Bağlı · yatay", widthDp = 800, heightDp = 360)
@Composable
private fun LiveConnectedLandscape() = CdtpTheme { LiveScreen(SampleStates.liveConnected, {}) }

@Preview(name = "Bağlı · yatay · koyu", widthDp = 800, heightDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LiveConnectedLandscapeDark() = CdtpTheme(darkTheme = true) { LiveScreen(SampleStates.liveConnected, {}) }

@Preview(name = "Kopma + toparlanma · yatay", widthDp = 800, heightDp = 360)
@Composable
private fun LiveGapLandscape() = CdtpTheme { LiveScreen(SampleStates.liveGapRecovering, {}) }

@Preview(name = "Kamera yok · dikey", widthDp = 400, heightDp = 860)
@Composable
private fun LiveNoCameraPortrait() = CdtpTheme { LiveScreen(SampleStates.liveNoCamera, {}) }

@Preview(name = "Yeniden bağlanıyor · dikey · koyu", widthDp = 400, heightDp = 860, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LiveReconnectingDark() = CdtpTheme(darkTheme = true) { LiveScreen(SampleStates.liveReconnecting, {}) }
