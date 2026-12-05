package com.cdtp_project.first.ui.vision

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cdtp_project.first.R
import com.cdtp_project.first.vision.camera.CameraMode
import com.cdtp_project.first.vision.camera.MarkerRole
import com.cdtp_project.first.vision.camera.Overlay
import com.cdtp_project.first.vision.camera.VisionController

/**
 * Kamera önizlemesi + üstünde bulunan marker'lar. Ekran açıkken kamera çalışır, kapanınca durur.
 * Önizlemeye dokununca odak ve pozlama o noktada kilitlenir.
 */
@Composable
fun CameraPreview(vision: VisionController, mode: CameraMode, overlay: Overlay?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result[Manifest.permission.CAMERA] == true
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (!granted) {
            TextButton(onClick = {
                launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            }) { Text(stringResource(R.string.vision_camera_permission), color = Color.White) }
            return@Box
        }
        val previewView = remember {
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FIT_CENTER
            }
        }
        // Kamera etkinliğin yaşam döngüsüne bağlanır (ekranlar arası geçişte kesilmesin diye).
        val owner = (context as? LifecycleOwner) ?: lifecycleOwner
        DisposableEffect(owner, mode) {
            val surface = previewView.surfaceProvider
            vision.attach(owner, surface, mode)
            onDispose { vision.detach(surface) }
        }
        // Ekran döndüğünde kamera yeniden açılmaz; yalnız yön bilgisi güncellenir.
        val configuration = LocalConfiguration.current
        LaunchedEffect(configuration.orientation) {
            previewView.display?.rotation?.let { vision.setDisplayRotation(it) }
        }
        AndroidView(
            factory = {
                previewView.apply {
                    setOnTouchListener { v, e ->
                        if (e.action == android.view.MotionEvent.ACTION_UP) {
                            vision.lockFocus(meteringPointFactory.createPoint(e.x, e.y))
                            v.performClick()
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (overlay != null) MarkerOverlay(overlay, Modifier.fillMaxSize())
        Text(
            text = stringResource(R.string.vision_tap_to_focus),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
        )
    }
}

/** Marker çerçevelerini, analiz tamponundan ekrana (döndürme + ortalayarak sığdırma) taşıyıp çizer. */
@Composable
private fun MarkerOverlay(o: Overlay, modifier: Modifier) {
    Canvas(modifier) {
        val rotated = o.rotationDegrees % 180 != 0
        val iw = if (rotated) o.height else o.width
        val ih = if (rotated) o.width else o.height
        val scale = minOf(size.width / iw, size.height / ih)
        val ox = (size.width - iw * scale) / 2
        val oy = (size.height - ih * scale) / 2
        fun map(x: Float, y: Float): Offset {
            val (rx, ry) = when (o.rotationDegrees) {
                90 -> (o.height - y) to x
                180 -> (o.width - x) to (o.height - y)
                270 -> y to (o.width - x)
                else -> x to y
            }
            return Offset(ox + rx * scale, oy + ry * scale)
        }
        for (m in o.markers) {
            val color = when (m.role) {
                MarkerRole.ROBOT -> Color(0xFF2ECC71)
                MarkerRole.STATION -> Color(0xFF3B82F6)
                MarkerRole.BOX -> Color(0xFFF59E0B)
                MarkerRole.BOARD -> Color(0xFF22D3EE)
                MarkerRole.OTHER -> Color(0xFF9CA3AF)
            }
            if (m.role == MarkerRole.BOARD) {
                for (i in 0 until m.corners.size / 2) drawCircle(color, 4.dp.toPx(), map(m.corners[2 * i], m.corners[2 * i + 1]))
                continue
            }
            val p = Path()
            for (i in 0 until 4) {
                val pt = map(m.corners[2 * i], m.corners[2 * i + 1])
                if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
            }
            p.close()
            drawPath(p, color, style = Stroke(width = 3.dp.toPx()))
        }
    }
}

/**
 * Önizleme kutusu, telefonun o anki yönündeki kamera görüntüsüyle aynı biçimde olsun: yatayda
 * 16:9, dikeyde 9:16 (dikeyde ekranı kaplamasın diye daha dar). Böylece siyah bant kalmaz.
 * Yatayda yükseklik, başlık çubuğuyla birlikte ekrana sığacak kadar sınırlanır.
 */
@Composable
fun Modifier.cameraAspect(): Modifier {
    val config = LocalConfiguration.current
    val portrait = config.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
    if (portrait) return this.fillMaxWidth(0.62f).aspectRatio(9f / 16f)
    val maxHeight = (config.screenHeightDp - 150).coerceAtLeast(160).dp
    return this.widthIn(max = maxHeight * (16f / 9f)).fillMaxWidth().aspectRatio(16f / 9f)
}
