package com.cdtp_project.first.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdtp_project.first.evaluation.TaskType
import com.cdtp_project.first.telemetry.ConnectionState
import com.cdtp_project.first.telemetry.ConnectionStats
import com.cdtp_project.first.telemetry.TelemetrySample
import java.util.Locale

@Composable
fun AppRoot(controller: AppController) {
    val state by controller.state.collectAsState()

    BackHandler(enabled = state.screen != Screen.Connection) { controller.back() }

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.screen) {
                Screen.Connection -> ConnectionScreen(state, controller)
                Screen.TaskSelection -> TaskSelectionScreen(controller)
                Screen.Live -> LiveScreen(state, controller)
                Screen.Result -> ResultScreen(state, controller)
            }
        }
    }
}

// ---------------- Bağlantı ----------------

@Composable
private fun ConnectionScreen(state: UiState, c: AppController) {
    Title("Bağlantı")
    ConnectionBadge(state.connectionState, state.stats)

    val connected = state.connectionState != ConnectionState.Disconnected
    if (connected) {
        OutlinedButton(onClick = c::disconnect, modifier = Modifier.fillMaxWidth()) { Text("Bağlantıyı kes") }
    } else {
        Button(onClick = c::connect, modifier = Modifier.fillMaxWidth()) { Text("Sahte kaynağa bağlan (test)") }
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
            Text("Bluetooth (ESP32) – hazırlanıyor")
        }
    }

    TelemetryCard(state.latestSample)
    StatsCard(state.stats, state.parseErrorCount)

    Button(onClick = c::goToTaskSelection, modifier = Modifier.fillMaxWidth()) { Text("Görev seçimine geç") }
}

// ---------------- Görev seçimi ----------------

@Composable
private fun TaskSelectionScreen(c: AppController) {
    Title("Görev seçimi")
    TaskType.entries.forEach { task ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { c.selectTask(task) },
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium)
                Text(task.successCriterion, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------------- Canlı izleme ----------------

@Composable
private fun LiveScreen(state: UiState, c: AppController) {
    Title(state.selectedTask?.title ?: "Canlı izleme")
    ConnectionBadge(state.connectionState, state.stats)

    Text(
        text = formatElapsed(state.elapsedMs),
        fontSize = 56.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth(),
    )

    TelemetryCard(state.latestSample)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row_("Hareket durumu", "—")
            Row_("Yön", "—")
            Text(
                "Görüntü işleme modülü bağlanınca dolacak.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    if (state.isTestRunning) {
        Button(onClick = c::stopTest, modifier = Modifier.fillMaxWidth()) { Text("Testi Bitir") }
    } else {
        Button(onClick = c::startTest, modifier = Modifier.fillMaxWidth()) { Text("Testi Başlat") }
    }
}

// ---------------- Sonuç ----------------

@Composable
private fun ResultScreen(state: UiState, c: AppController) {
    val r = state.lastResult
    Title("Sonuç")
    if (r != null) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row_("Görev", r.task.title)
                Row_("Süre", formatElapsed(r.durationMs))
                Row_("Son şarj", r.lastSample?.let { "%${it.batteryPct}" } ?: "—")
                Row_("Son eğim", r.lastSample?.let { formatTilt(it.tiltDeg) } ?: "—")
                Row_("Kopma sayısı", r.stats.dropoutCount.toString())
                Row_("Kayıp satır", r.stats.lostLines.toString())
                Spacer(Modifier.height(8.dp))
                Text(
                    "Geçti/kaldı değerlendirmesi ve kalıcı kayıt sonraki aşamada eklenecek.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    Button(onClick = c::newTest, modifier = Modifier.fillMaxWidth()) { Text("Yeni test") }
}

// ---------------- Ortak parçalar ----------------

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun ConnectionBadge(state: ConnectionState, stats: ConnectionStats) {
    val (label, color) = when {
        stats.isDroppedOut -> "Bağlantı koptu (> 2 s)" to Color(0xFFC62828)
        state == ConnectionState.Connected -> "Bağlı" to Color(0xFF2E7D32)
        state == ConnectionState.Connecting -> "Bağlanıyor…" to Color(0xFFF9A825)
        else -> "Bağlı değil" to Color.Gray
    }
    Text(label, color = color, fontWeight = FontWeight.Bold)
}

@Composable
private fun TelemetryCard(sample: TelemetrySample?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row_("Şarj", sample?.let { "%${it.batteryPct}" } ?: "—")
            Row_("Eğim", sample?.let { formatTilt(it.tiltDeg) } ?: "—")
        }
    }
}

@Composable
private fun StatsCard(stats: ConnectionStats, parseErrors: Long) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row_("Alınan satır", stats.samplesReceived.toString())
            Row_("Kayıp satır", stats.lostLines.toString())
            Row_("Bozuk satır", parseErrors.toString())
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row_("Kopma sayısı", stats.dropoutCount.toString())
            Row_("En uzun boşluk", "${stats.longestGapMs} ms")
        }
    }
}

@Composable
private fun Row_(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatTilt(deg: Double) = String.format(Locale.forLanguageTag("tr-TR"), "%.2f°", deg)
