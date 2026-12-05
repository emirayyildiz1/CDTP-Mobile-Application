package com.cdtp_project.first.ui.vision

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cdtp_project.first.R
import com.cdtp_project.first.vision.camera.CameraMode
import com.cdtp_project.first.vision.camera.VisionController
import com.cdtp_project.first.vision.camera.VisionUiState

private val Scrim = Color.Black.copy(alpha = 0.55f)

/**
 * Tam ekran kamera (telefonu yerleştirirken). Durum çubukları gizlenir; üstte çıkış düğmesi ve
 * kurulum durumu, sağ altta "Testi Başlat". Geri hareketi tam ekrandan çıkar.
 *
 * @param blockedReason doluysa "Testi Başlat" pasif, neden üstte yazar.
 */
@Composable
fun FullscreenCamera(
    vision: VisionController,
    state: VisionUiState,
    task: String?,
    blockedReason: String?,
    onStart: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)
    ImmersiveMode()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(vision, CameraMode.MEASURE, state.overlay, Modifier.fillMaxSize())

        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
            Row(
                Modifier.align(Alignment.TopStart),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                FilledIconButton(
                    onClick = onExit,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Scrim, contentColor = Color.White),
                ) {
                    Icon(painterResource(R.drawable.ic_fullscreen_exit), contentDescription = stringResource(R.string.vision_exit_fullscreen))
                }
                Column(
                    Modifier
                        .widthIn(max = 420.dp)
                        .background(Scrim, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    task?.let { Text(it, color = Color.White, style = MaterialTheme.typography.titleSmall) }
                    Text(
                        text = blockedReason ?: "İstasyon ve robot görünüyor. Teste hazır.",
                        color = if (blockedReason == null) Color(0xFF6EE7A0) else Color(0xFFFFD166),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.setup?.warnings?.forEach {
                        Text(it, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Button(
                onClick = onStart,
                enabled = blockedReason == null,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = Scrim,
                    disabledContentColor = Color.White.copy(alpha = 0.6f),
                ),
                modifier = Modifier.align(Alignment.BottomEnd).heightIn(min = 56.dp),
            ) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(24.dp))
                Text(
                    stringResource(R.string.action_start_test),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** Tam ekranda durum ve gezinme çubuklarını gizler; kenardan kaydırınca geçici görünürler. */
@Composable
private fun ImmersiveMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
