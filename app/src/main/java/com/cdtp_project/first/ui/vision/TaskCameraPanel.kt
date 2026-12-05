package com.cdtp_project.first.ui.vision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.vision.camera.CameraMode
import com.cdtp_project.first.vision.camera.VisionController
import com.cdtp_project.first.vision.camera.VisionUiState

/**
 * Görev seçimindeki kamera alanı: önizleme ve kurulum durumu. Telefon test öncesi buradan
 * yerleştirilir (şartname 5.2: telefon robotun hareket alanını görecek şekilde sabitlenir).
 * Sağ üstteki düğme önizlemeyi tam ekran açar ([FullscreenCamera]).
 */
@Composable
fun TaskCameraPanel(
    vision: VisionController,
    state: VisionUiState,
    onFullscreen: (() -> Unit)? = null,
    /** Sahte senaryo seçiliyse adı: test kameradan ve robottan değil ondan beslenir. */
    fakeScenario: String? = null,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Kamera")
        if (fakeScenario != null) {
            StatusLabel(
                StatusLevel.WARNING,
                "Sahte senaryo seçili: $fakeScenario. Test kamera ve robot verisini kullanmaz. " +
                    "Kapatmak için: Ayarlar → Kamera testi → Geliştirici araçları.",
            )
        }
        Box(Modifier.cameraAspect().align(Alignment.CenterHorizontally)) {
            CameraPreview(vision, CameraMode.MEASURE, state.overlay, Modifier.fillMaxSize())
            if (onFullscreen != null) {
                FilledIconButton(
                    onClick = onFullscreen,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_fullscreen), contentDescription = stringResource(R.string.vision_fullscreen))
                }
            }
        }
        val reason = cameraStartBlockedReason(state)
        if (reason == null) {
            StatusLabel(StatusLevel.OK, "İstasyon ve robot görünüyor. Kayıt \"Testi Başlat\" ile başlar.")
        }
        state.setup?.warnings?.forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Kamera kurulumu "Testi Başlat"ı engelliyorsa nedeni (rapor 2.2: istasyon veya robot marker'ı
 * görünmüyorsa test başlatılamaz); engel yoksa `null`.
 */
fun cameraStartBlockedReason(state: VisionUiState): String? = when {
    state.error != null -> state.error
    !state.cameraReady -> "Kamera açılıyor."
    state.setup == null -> "Marker'lar aranıyor."
    !state.setup.ok -> state.setup.errors.first()
    else -> null
}
