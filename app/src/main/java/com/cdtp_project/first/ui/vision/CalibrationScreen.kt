package com.cdtp_project.first.ui.vision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.AppConfig
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.KeyValueRow
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.vision.camera.CameraMode
import com.cdtp_project.first.vision.camera.VisionController

/** Kamera ayarlaması (rapor 1.4): ChArUco tahtasıyla, uygulamanın kendi kamera akışında. */
@Composable
fun CalibrationScreen(vision: VisionController, onBack: () -> Unit) {
    val s by vision.state.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    val target = AppConfig.vision.calibrationTargetViews
    val minViews = 15

    ScreenScaffold(title = stringResource(R.string.screen_calibration), onBack = onBack) {
        StatusStrip(
            level = if (s.calibrationBoardVisible) StatusLevel.OK else StatusLevel.WARNING,
            text = (if (s.calibrationBoardVisible) stringResource(R.string.calib_board_visible)
            else stringResource(R.string.calib_board_not_visible)) + " · ${s.calibrationViews}/$target görüntü",
        )
        CameraPreview(vision, CameraMode.CALIBRATE, s.overlay, Modifier.cameraAspect().align(Alignment.CenterHorizontally))
        Text(stringResource(R.string.calib_intro), style = MaterialTheme.typography.bodyMedium)
        KeyValueRow("Odak", if (s.focusLocked) "kilitli" else "otomatik (kilitlemek için dokunun)")

        PrimaryAction(
            text = if (s.calibrationBusy) "Hesaplanıyor…" else stringResource(R.string.calib_compute),
            onClick = {
                vision.computeCalibration { r ->
                    message = r?.let { "Kaydedildi: hata %.2f px, %d görüntü.".format(it.rmsPx ?: 0.0, it.views ?: 0) }
                        ?: "Hesaplanamadı. Daha çok ve farklı görüntü toplayın."
                }
            },
            enabled = !s.calibrationBusy && s.calibrationViews >= minViews,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vision.resetCalibration(); message = null }) { Text(stringResource(R.string.calib_reset)) }
            OutlinedButton(onClick = { vision.forgetCalibration(); message = null }) { Text(stringResource(R.string.calib_forget)) }
        }

        SectionLabel(stringResource(R.string.calib_current))
        s.intrinsics?.let {
            KeyValueRow("Kaynak", it.source)
            KeyValueRow("Çözünürlük", "${it.width}x${it.height}")
            KeyValueRow("fx, fy", "%.1f, %.1f".format(it.fx, it.fy))
            KeyValueRow("cx, cy", "%.1f, %.1f".format(it.cx, it.cy))
            KeyValueRow("Hata", it.rmsPx?.let { r -> "%.3f px (0,5 altı iyi)".format(r) } ?: "—")
        }
        s.analysisSize?.let { KeyValueRow("Analiz çözünürlüğü", "${it.width}x${it.height}") }
    }
}
