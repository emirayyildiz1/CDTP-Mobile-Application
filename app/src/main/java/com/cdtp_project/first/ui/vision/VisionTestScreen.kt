package com.cdtp_project.first.ui.vision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.components.InstrumentTile
import com.cdtp_project.first.ui.components.KeyValueRow
import com.cdtp_project.first.ui.components.PrimaryAction
import com.cdtp_project.first.ui.components.ScreenScaffold
import com.cdtp_project.first.ui.components.SectionLabel
import com.cdtp_project.first.ui.components.StatusLevel
import com.cdtp_project.first.ui.components.StatusStrip
import com.cdtp_project.first.ui.model.label
import com.cdtp_project.first.vision.FakeScenario
import com.cdtp_project.first.vision.RobotMarkerUse
import com.cdtp_project.first.vision.camera.CameraMode
import com.cdtp_project.first.vision.camera.VisionController
import com.cdtp_project.first.vision.camera.VisionUiState
import com.cdtp_project.first.vision.logic.SessionSummary

/**
 * Kamera testi: görüntü işleme modülünün bütün çıktıları tek ekranda (görüntü işleme raporu
 * İP2–İP3). Kurulum geçince test başlatılır; test boyunca kare kare kayıt (ve istenirse video)
 * tutulur, bitince özet gösterilir. Kayıtlar bilgisayardaki prototiple karşılaştırılabilir.
 */
@Composable
fun VisionTestScreen(
    vision: VisionController,
    developerEnabled: Boolean,
    onBack: () -> Unit,
    fakeScenario: FakeScenario? = null,
    onFakeScenario: ((FakeScenario?) -> Unit)? = null,
) {
    val s by vision.state.collectAsState()
    var recordVideo by rememberSaveable { mutableStateOf(true) }

    ScreenScaffold(title = stringResource(R.string.screen_vision_test), onBack = onBack) {
        StatusStrip(level = statusLevel(s), text = statusText(s))

        CameraPreview(vision, CameraMode.MEASURE, s.overlay, Modifier.cameraAspect().align(Alignment.CenterHorizontally))

        // Marker seçimi (yan / üst / ikisi)
        Text(stringResource(R.string.vision_markers_label), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                RobotMarkerUse.SIDE_ONLY to R.string.vision_use_side,
                RobotMarkerUse.TOP_ONLY to R.string.vision_use_top,
                RobotMarkerUse.BOTH to R.string.vision_use_both,
            ).forEach { (use, text) ->
                FilterChip(
                    selected = s.markerUse == use,
                    onClick = { vision.setMarkerUse(use) },
                    enabled = !s.running,
                    label = { Text(stringResource(text)) },
                )
            }
        }

        // Başlat / bitir
        if (s.running) {
            PrimaryAction(stringResource(R.string.vision_stop), onClick = { vision.stopSession() })
        } else {
            PrimaryAction(
                stringResource(R.string.vision_start),
                onClick = { vision.startSession(recordVideo && s.videoAvailable) },
                enabled = s.cameraReady && s.setup?.ok == true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = recordVideo && s.videoAvailable, onCheckedChange = { recordVideo = it }, enabled = s.videoAvailable)
                Text(stringResource(R.string.vision_record_video))
            }
        }

        Readings(s)

        SectionLabel(stringResource(R.string.vision_section_setup))
        SetupDetails(s)
        TextButton(onClick = { vision.setDockHere() }) { Text(stringResource(R.string.vision_set_dock)) }

        s.summary?.let {
            SectionLabel(stringResource(R.string.vision_section_summary))
            SummaryDetails(it, s.summaryDir)
        }

        if (developerEnabled) {
            SectionLabel(stringResource(R.string.vision_section_dev))
            OutlinedButton(onClick = { vision.processTestVideos() }, enabled = !s.running) {
                Text(stringResource(R.string.vision_process_videos))
            }
            s.fileProgress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (onFakeScenario != null) {
                Text(
                    "Sahte senaryo (görev akışını kamerasız ve robotsuz denemek için). Seçiliyken Görev seçimi'ndeki " +
                        "testler kameradan ve robottan değil bu senaryodan beslenir: görüntü ve robot satırları (eğim, pil) sahte.",
                    style = MaterialTheme.typography.bodySmall,
                )
                (listOf<FakeScenario?>(null) + FakeScenario.entries).forEach { sc ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().selectable(selected = fakeScenario == sc, onClick = { onFakeScenario(sc) }),
                    ) {
                        androidx.compose.material3.RadioButton(selected = fakeScenario == sc, onClick = null)
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(sc?.title ?: "Kapalı (gerçek kamera ve robot)")
                            sc?.let {
                                Text(
                                    "Beklenen: ${it.expected}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusLevel(s: VisionUiState): StatusLevel = when {
    s.error != null -> StatusLevel.ERROR
    !s.cameraReady -> StatusLevel.NEUTRAL
    s.running && s.sample?.visionLost == true -> StatusLevel.ERROR
    s.running && s.sample?.predicted == true -> StatusLevel.WARNING
    s.running -> StatusLevel.OK
    s.setup?.ok == true -> StatusLevel.OK
    else -> StatusLevel.WARNING
}

private fun statusText(s: VisionUiState): String {
    s.error?.let { return it }
    if (!s.cameraReady) return "Kamera açılıyor…"
    if (s.running) {
        val t = s.last?.sessionMs?.let { "%.1f s".format(it / 1000.0) } ?: ""
        val rec = if (s.recordingVideo) " · video kaydı" else ""
        return when {
            s.sample?.visionLost == true -> "Görüş kaybı: robot 1 s'den uzun süredir görünmüyor · $t"
            s.sample?.predicted == true -> "Robot görünmüyor, konum tahminle sürüyor · $t"
            else -> "Test sürüyor · $t$rec"
        }
    }
    val setup = s.setup ?: return "Marker'lar aranıyor…"
    return if (setup.ok) "Kurulum hazır. Test başlatılabilir." else setup.errors.first()
}

@Composable
private fun Readings(s: VisionUiState) {
    val sample = s.sample
    SectionLabel(stringResource(R.string.vision_section_now))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        InstrumentTile(
            label = stringResource(R.string.vision_position),
            value = sample?.positionM?.let { "%.1f, %.1f".format(it.x * 100, it.y * 100) },
            unit = "cm", modifier = Modifier.weight(1f),
        )
        InstrumentTile(
            label = stringResource(R.string.vision_heading),
            value = sample?.headingDeg?.let { "%.1f".format(it) },
            unit = "°", modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        InstrumentTile(
            label = stringResource(R.string.vision_motion), value = sample?.motion?.label(), unit = null,
            valueMinSize = 14.sp, modifier = Modifier.weight(1f),
        )
        InstrumentTile(
            label = stringResource(R.string.vision_direction), value = sample?.direction?.label(), unit = null,
            valueMinSize = 14.sp, modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        InstrumentTile(
            label = stringResource(R.string.vision_distance),
            value = sample?.distanceTravelledM?.let { "%.1f".format(it * 100) }, unit = "cm", modifier = Modifier.weight(1f),
        )
        InstrumentTile(
            label = stringResource(R.string.vision_turn),
            value = sample?.headingChangeDeg?.let { "%+.0f".format(it) }, unit = "°", modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        InstrumentTile(
            label = stringResource(R.string.vision_box),
            value = when (sample?.boxOnRobot) {
                true -> "Yakın"; false -> "Uzak"; null -> null
            }?.let { v -> sample?.boxDistanceM?.let { "$v · %.0f cm".format(it * 100) } ?: v },
            unit = null, valueMinSize = 14.sp, modifier = Modifier.weight(1f),
        )
        InstrumentTile(
            label = stringResource(R.string.vision_dock),
            value = when (sample?.docked) { true -> "Yerleşti"; false -> "Hayır"; null -> null },
            unit = null, valueMinSize = 14.sp, modifier = Modifier.weight(1f),
        )
    }
    val measured = when {
        sample == null -> "—"
        sample.visionLost -> "kayıp"
        sample.predicted -> "tahmin"
        sample.markerVisible -> "ölçüldü"
        else -> "yok"
    }
    KeyValueRow("Bu kare", measured + (s.last?.reprojPx?.let { " · hata %.2f px".format(it) } ?: ""))
    KeyValueRow("Kare hızı / gecikme", "%.1f kare/s · %s".format(s.fps, s.latencyMs?.let { "$it ms" } ?: "—"))
    KeyValueRow("Kare işleme süresi", s.processingMs?.let { "$it ms" } ?: "—")
    KeyValueRow("Görülen marker'lar", s.overlay?.markers?.joinToString(" ") { it.id.toString() }?.ifEmpty { "yok" } ?: "—")
}

@Composable
private fun SetupDetails(s: VisionUiState) {
    val setup = s.setup
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        setup?.camera?.let {
            KeyValueRow("Telefon", "%.0f cm yükseklik · %.0f° aşağı · istasyona %.0f cm".format(it.heightCm, it.tiltDownDeg, it.distanceToStationCm))
        }
        if (setup != null) {
            KeyValueRow("Son 2 s'de görülme", "istasyon %%%.0f · robot %%%.0f".format(100 * setup.stationFraction, 100 * setup.robotFraction))
            setup.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            setup.warnings.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        s.intrinsics?.let {
            KeyValueRow("Kamera ayarlaması", if (s.intrinsicsFromPhone) "telefonda yapıldı" else "bilgisayardan (doğrulanmadı)")
            KeyValueRow("Ayarlama hatası", it.rmsPx?.let { r -> "%.2f px · %d görüntü".format(r, it.views ?: 0) } ?: "—")
        }
        s.analysisSize?.let { KeyValueRow("Analiz çözünürlüğü", "${it.width}x${it.height}") }
        KeyValueRow("Odak", if (s.focusLocked) "kilitli" else "otomatik (kilitlemek için dokunun)")
        s.dockTarget?.let { KeyValueRow("Yerleşme noktası", "%.1f, %.1f cm · %.0f°".format(it.xCm, it.yCm, it.headingDeg)) }
    }
}

@Composable
private fun SummaryDetails(m: SessionSummary, dir: String?) {
    val pct = { n: Int -> if (m.frames > 0) "%%%.1f".format(100.0 * n / m.frames) else "—" }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        KeyValueRow("Süre", "%.1f s · %d kare · %.1f kare/s".format(m.durationMs / 1000.0, m.frames, m.meanFps))
        KeyValueRow("Robot görülen kare", pct(m.robotSeenFrames))
        KeyValueRow("Güvenilir ölçüm", pct(m.reliableFrames))
        KeyValueRow("Tahminle sürdürülen", "${m.predictedFrames} kare")
        KeyValueRow("Görüş kaybı (>1 s)", "${m.visionLostEvents} kez · en uzun boşluk %.1f s".format(m.longestGapMs / 1000.0))
        KeyValueRow("Atlanan sıçrama", "${m.rejectedJumps} kare")
        m.meanLatencyMs?.let { KeyValueRow("Gecikme", "ort. %.0f ms · en çok %d ms".format(it, m.maxLatencyMs ?: 0)) }
        m.netDistanceCm?.let { KeyValueRow("Net mesafe", "%.1f cm".format(it)) }
        m.progressCm?.let { KeyValueRow("İleri (+) / geri (−)", "%+.1f cm".format(it)) }
        KeyValueRow("Yürünen yol", "%.1f cm".format(m.pathLengthCm))
        m.headingChangeDeg?.let { KeyValueRow("Yön değişimi", "%+.1f°".format(it)) }
        m.endCm?.let { KeyValueRow("Son konum", "%.1f, %.1f cm · %.0f°".format(it.first, it.second, it.third)) }
        if (m.boxEvents.isNotEmpty()) {
            KeyValueRow("Kutu", m.boxEvents.joinToString(" · ") { "%.1f s %s".format(it.atMs / 1000.0, if (it.value) "yakın" else "uzak") })
        }
        if (m.dockEvents.isNotEmpty()) {
            KeyValueRow("Yerleşme", m.dockEvents.joinToString(" · ") { "%.1f s %s".format(it.atMs / 1000.0, if (it.value) "evet" else "hayır") })
        }
        Text("Hareket dilimleri", style = MaterialTheme.typography.bodyMedium)
        m.motionSegments.filter { it.endMs - it.startMs >= 200 }.forEach { seg ->
            val what = listOfNotNull(seg.motion?.label(), seg.direction?.label()).joinToString(" · ").ifEmpty { "—" }
            Text("%.1f–%.1f s  %s".format(seg.startMs / 1000.0, seg.endMs / 1000.0, what), style = MaterialTheme.typography.bodySmall)
        }
        dir?.let { Text("Kayıt: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
