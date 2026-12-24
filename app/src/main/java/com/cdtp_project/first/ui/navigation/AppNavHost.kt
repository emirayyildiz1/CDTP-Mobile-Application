package com.cdtp_project.first.ui.navigation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cdtp_project.first.AppContainer
import com.cdtp_project.first.devtools.DeveloperScreen
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.ui.model.ConnectionProblem
import com.cdtp_project.first.ui.model.LiveUiState
import com.cdtp_project.first.ui.model.RobotSourceKind
import com.cdtp_project.first.ui.model.SourceKind
import com.cdtp_project.first.ui.screens.ConnectionScreen
import com.cdtp_project.first.ui.screens.DeviceActions
import com.cdtp_project.first.ui.screens.HistoryScreen
import com.cdtp_project.first.ui.screens.LiveScreen
import com.cdtp_project.first.ui.screens.LiveTelemetryScreen
import com.cdtp_project.first.ui.screens.ResultScreen
import com.cdtp_project.first.ui.screens.SettingsScreen
import com.cdtp_project.first.ui.screens.TaskSelectScreen

/*
 * Ekranlar yalnız durum (ui/model) alır. Eldiven ConnectionController'dan, robot RobotConnection'dan
 * gelir; Canlı telemetri ekranında LiveTelemetryViewModel ikisini birleştirir.
 * Henüz bağlı olmayan katmanlar için dürüst boş durumlar verilir: değerlendirme ve kayıt yok.
 * Adım 6: görev seçimi ve "Testi Başlat"
 * koşulu TestSession'dan; adım 7: ResultUiState Evaluator'dan; adım 8: Geçmiş Room'dan gelir.
 */
@Composable
fun AppNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val developerEnabled by container.developerMode.enabled.collectAsState()

    // Geçici: adım 6'da TestSession'a taşınacak.
    var selectedTaskName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedTask = selectedTaskName?.let(TaskType::valueOf)
    val controller = container.connection
    val connection by controller.state.collectAsState()
    val withBluetooth = rememberBluetoothGate(container.bleScanner, controller::reportProblem)
    val robot = container.robot
    val robotState by robot.state.collectAsState()
    val withRobotBluetooth = rememberBluetoothGate(container.bleScanner, robot::reportProblem)

    NavHost(navController = nav, startDestination = Route.Start.path) {
        composable(Route.Connection.path) {
            fun scanWith(startScan: () -> Unit, onProblem: (ConnectionProblem) -> Unit) {
                if (container.bleScanner.locationReady()) startScan() else onProblem(ConnectionProblem.LOCATION_OFF)
            }
            ConnectionScreen(
                robot = robotState,
                glove = connection,
                developerEnabled = developerEnabled,
                robotActions = DeviceActions(
                    onSelectDevice = { robot.selectDevice(it.address) },
                    onScan = { withRobotBluetooth { scanWith(robot::startScan, robot::reportProblem) } },
                    onConnect = when {
                        robotState.source != RobotSourceKind.BLE -> robot::connect
                        robotState.selectedAddress == null -> null
                        else -> ({ withRobotBluetooth(robot::connect) })
                    },
                    onDisconnect = robot::disconnect,
                ),
                gloveActions = DeviceActions(
                    onSelectDevice = { controller.selectDevice(it.address) },
                    onScan = { withBluetooth { scanWith(controller::startScan, controller::reportProblem) } },
                    onConnect = when {
                        connection.source == SourceKind.FAKE -> controller::connect
                        connection.selectedAddress == null -> null
                        else -> ({ withBluetooth(controller::connect) })
                    },
                    onDisconnect = controller::disconnect,
                ),
                onSelectRobotSource = robot::selectSource,
                onSelectGloveSource = controller::selectSource,
                onOpenAppSettings = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                },
                onOpenLiveTelemetry = { nav.open(Route.LiveTelemetry) },
                onOpenTaskSelect = { nav.open(Route.TaskSelect) },
                onOpenHistory = { nav.open(Route.History) },
                onOpenSettings = { nav.open(Route.Settings) },
            )
        }
        composable(Route.LiveTelemetry.path) {
            val viewModel = viewModel { container.liveTelemetryViewModel() }
            val live by viewModel.state.collectAsState()
            LiveTelemetryScreen(
                state = live,
                onBack = { nav.popBackStack() },
                onOpenConnection = { nav.popBackStack(Route.Connection.path, inclusive = false) },
            )
        }
        composable(Route.TaskSelect.path) {
            TaskSelectScreen(
                selected = selectedTask,
                // Adım 6: bağlantı yoksa neden burada yazacak.
                startBlockedReason = null,
                onSelect = { selectedTaskName = it.name },
                onBack = { nav.popBackStack() },
                onStartTest = { nav.open(Route.Live) },
            )
        }
        composable(Route.Live.path) {
            LiveScreen(
                state = LiveUiState(
                    task = selectedTask,
                    link = robotState.link,
                    batteryPct = robotState.telemetry?.batteryPct,
                    tiltDeg = robotState.telemetry?.tiltDeg,
                    stats = robotState.stats,
                ),
                onFinishTest = {
                    // Canlı izleme geri yığınından çıkar; Sonuç'tan geri, Görev seçimine döner.
                    nav.navigate(Route.Result.path) {
                        popUpTo(Route.TaskSelect.path)
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(Route.Result.path) {
            ResultScreen(
                state = null,
                onNewTest = { nav.popBackStack(Route.TaskSelect.path, inclusive = false) },
            )
        }
        composable(Route.History.path) {
            HistoryScreen(rows = emptyList(), onBack = { nav.popBackStack() })
        }
        composable(Route.Settings.path) {
            SettingsScreen(
                developerEnabled = developerEnabled,
                onVersionTapped = {
                    if (container.developerMode.onVersionTapped()) nav.open(Route.Developer)
                },
                onOpenDeveloper = { nav.open(Route.Developer) },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Route.Developer.path) {
            DeveloperScreen(onBack = { nav.popBackStack() })
        }
    }
}

private fun NavHostController.open(route: Route) {
    navigate(route.path) { launchSingleTop = true }
}
