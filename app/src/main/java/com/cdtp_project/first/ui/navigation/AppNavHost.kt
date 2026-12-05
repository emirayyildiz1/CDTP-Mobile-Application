package com.cdtp_project.first.ui.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cdtp_project.first.R
import com.cdtp_project.first.ui.model.title
import com.cdtp_project.first.ui.vision.FullscreenCamera
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cdtp_project.first.AppContainer
import com.cdtp_project.first.devtools.DeveloperScreen
import com.cdtp_project.first.session.SessionPhase
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.ui.model.ConnectionUiState
import com.cdtp_project.first.ui.model.LiveUiState
import com.cdtp_project.first.ui.model.SourceKind
import com.cdtp_project.first.ui.screens.ConnectionScreen
import com.cdtp_project.first.ui.screens.HistoryScreen
import com.cdtp_project.first.ui.screens.LiveScreen
import com.cdtp_project.first.ui.screens.ResultScreen
import com.cdtp_project.first.ui.screens.SettingsScreen
import com.cdtp_project.first.ui.screens.TaskSelectScreen
import com.cdtp_project.first.ui.vision.CalibrationScreen
import com.cdtp_project.first.ui.vision.CameraPreview
import com.cdtp_project.first.ui.vision.TaskCameraPanel
import com.cdtp_project.first.ui.vision.cameraStartBlockedReason
import com.cdtp_project.first.ui.vision.VisionTestScreen
import com.cdtp_project.first.vision.camera.CameraMode

/*
 * Ekranlar yalnız durum (ui/model) alır. Görev akışı, değerlendirme, kayıt ve rapor
 * SessionManager'dan (adım 6–9), kamera VisionController'dan gelir. Kalan: adım 3–4 ve 10
 * (TelemetrySource + LinkMonitor + Bluetooth) bağlanınca SessionManager.attachTelemetry ile
 * telemetri değerlendirmeye ve Canlı izlemeye girer; ConnectionUiState Bluetooth katmanından gelir.
 */
@Composable
fun AppNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val developerEnabled by container.developerMode.enabled.collectAsState()

    // Geçici: adım 6'da TestSession'a taşınacak.
    var selectedTaskName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedTask = selectedTaskName?.let(TaskType::valueOf)
    // Geçici: adım 10'da bağlantı katmanına taşınacak.
    var sourceName by rememberSaveable { mutableStateOf(SourceKind.ROBOT_BLUETOOTH.name) }

    NavHost(navController = nav, startDestination = Route.Start.path) {
        composable(Route.Connection.path) {
            ConnectionScreen(
                state = ConnectionUiState(source = SourceKind.valueOf(sourceName)),
                developerEnabled = developerEnabled,
                onSelectSource = { sourceName = it.name },
                onSelectDevice = {},
                onConnect = null,
                onDisconnect = {},
                onOpenBluetoothSettings = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                },
                onOpenTaskSelect = { nav.open(Route.TaskSelect) },
                onOpenHistory = { nav.open(Route.History) },
                onOpenSettings = { nav.open(Route.Settings) },
            )
        }
        composable(Route.TaskSelect.path) {
            // Görüntü işleme: kamera görev seçiminde açılır; istasyon veya robot görünmüyorsa test başlamaz.
            val visionState by container.vision.state.collectAsState()
            val fake by container.sessions.fakeScenario.collectAsState()
            var cameraFullscreen by rememberSaveable { mutableStateOf(false) }
            // Adım 6: bağlantı yoksa neden burada yazacak. Sahte görüntü seçiliyse kamera şartı aranmaz.
            val startBlockedReason = if (fake != null) null else cameraStartBlockedReason(visionState)
            val startTest = {
                // "Testi Başlat": süre, kayıt, ölçüm ve kamera kaydı bu anda başlar (şartname 5.2).
                cameraFullscreen = false
                selectedTask?.let { container.sessions.start(it) }
                nav.open(Route.Live)
            }
            if (cameraFullscreen) {
                FullscreenCamera(
                    vision = container.vision,
                    state = visionState,
                    task = selectedTask?.title(),
                    blockedReason = startBlockedReason
                        ?: if (selectedTask == null) stringResource(R.string.task_select_none) else null,
                    onStart = startTest,
                    onExit = { cameraFullscreen = false },
                )
            } else {
                TaskSelectScreen(
                    selected = selectedTask,
                    startBlockedReason = startBlockedReason,
                    onSelect = { selectedTaskName = it.name; container.sessions.select(it) },
                    onBack = { nav.popBackStack() },
                    onStartTest = startTest,
                    cameraContent = {
                        TaskCameraPanel(container.vision, visionState, onFullscreen = { cameraFullscreen = true }, fakeScenario = fake?.title)
                    },
                )
            }
        }
        composable(Route.Live.path) {
            // Oturum "Testi Başlat"ta başladı (SessionManager): süre, kayıt, ölçüm ve kamera kaydı.
            // Testi Bitir ya da otomatik bitişten sonra karar verilince Sonuç ekranına geçilir.
            val visionState by container.vision.state.collectAsState()
            val live by container.sessions.live.collectAsState()
            DisposableEffect(Unit) {
                onDispose { container.sessions.finish() }
            }
            LaunchedEffect(live.phase) {
                if (live.phase == SessionPhase.EVALUATED) {
                    // Canlı izleme geri yığınından çıkar; Sonuç'tan geri, Görev seçimine döner.
                    nav.navigate(Route.Result.path) {
                        popUpTo(Route.TaskSelect.path)
                        launchSingleTop = true
                    }
                }
            }
            val sample = live.vision
            LiveScreen(
                state = LiveUiState(
                    task = live.task ?: selectedTask,
                    elapsedMs = live.elapsedMs,
                    batteryPct = live.batteryPct,
                    batteryMv = live.batteryMv,
                    tiltDeg = live.tiltDeg,
                    recovering = live.recovering,
                    cameraConnected = visionState.cameraReady && sample != null && !sample.visionLost,
                    motion = sample?.motion,
                    direction = sample?.direction,
                ),
                cameraContent = { modifier ->
                    CameraPreview(container.vision, CameraMode.MEASURE, visionState.overlay, modifier)
                },
                onFinishTest = { container.sessions.finish() },
            )
        }
        composable(Route.Result.path) {
            val result by container.sessions.result.collectAsState()
            ResultScreen(
                state = result?.ui,
                onNewTest = {
                    if (!nav.popBackStack(Route.TaskSelect.path, inclusive = false)) nav.open(Route.TaskSelect)
                },
                onShareReport = result?.reportFile?.let { { container.sessions.shareIntent()?.let(context::startActivity) } },
                onAddNote = result?.let { { text: String -> container.sessions.addNote(text) } },
                // Rapor telefonun kendi PDF görüntüleyicisinde açılır; yoksa paylaşma menüsü açılır.
                onViewReport = result?.reportFile?.let {
                    {
                        try {
                            container.sessions.viewIntent()?.let(context::startActivity)
                        } catch (_: ActivityNotFoundException) {
                            container.sessions.shareIntent()?.let(context::startActivity)
                        }
                    }
                },
            )
        }
        composable(Route.History.path) {
            val rows by container.sessions.history.collectAsState()
            LaunchedEffect(Unit) { container.sessions.loadHistory() }
            HistoryScreen(
                rows = rows,
                onBack = { nav.popBackStack() },
                onOpen = { row ->
                    container.sessions.openStored(row.sessionId)
                    nav.open(Route.Result)
                },
            )
        }
        composable(Route.Settings.path) {
            SettingsScreen(
                developerEnabled = developerEnabled,
                onVersionTapped = {
                    if (container.developerMode.onVersionTapped()) nav.open(Route.Developer)
                },
                onOpenDeveloper = { nav.open(Route.Developer) },
                onBack = { nav.popBackStack() },
                onOpenVisionTest = { nav.open(Route.VisionTest) },
                onOpenCalibration = { nav.open(Route.Calibration) },
            )
        }
        composable(Route.VisionTest.path) {
            val fake by container.sessions.fakeScenario.collectAsState()
            VisionTestScreen(
                container.vision, developerEnabled, onBack = { nav.popBackStack() },
                fakeScenario = fake, onFakeScenario = container.sessions::setFakeScenario,
            )
        }
        composable(Route.Calibration.path) {
            CalibrationScreen(container.vision, onBack = { nav.popBackStack() })
        }
        composable(Route.Developer.path) {
            DeveloperScreen(onBack = { nav.popBackStack() })
        }
    }
}

private fun NavHostController.open(route: Route) {
    navigate(route.path) { launchSingleTop = true }
}
