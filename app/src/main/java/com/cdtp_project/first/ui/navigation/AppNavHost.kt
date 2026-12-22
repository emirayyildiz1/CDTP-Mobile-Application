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
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cdtp_project.first.AppContainer
import com.cdtp_project.first.devtools.DeveloperScreen
import com.cdtp_project.first.session.TaskType
import com.cdtp_project.first.ui.model.ConnectionProblem
import com.cdtp_project.first.ui.model.LiveUiState
import com.cdtp_project.first.ui.model.SourceKind
import com.cdtp_project.first.ui.screens.ConnectionScreen
import com.cdtp_project.first.ui.screens.HistoryScreen
import com.cdtp_project.first.ui.screens.LiveScreen
import com.cdtp_project.first.ui.screens.ResultScreen
import com.cdtp_project.first.ui.screens.SettingsScreen
import com.cdtp_project.first.ui.screens.TaskSelectScreen

/*
 * Ekranlar yalnız durum (ui/model) alır. Bağlantı ve telemetri ConnectionController'dan gelir.
 * Henüz bağlı olmayan katmanlar için dürüst boş durumlar verilir: değerlendirme ve kayıt yok.
 * Adım 4: bağlantı istatistikleri LinkMonitor'dan; adım 6: görev seçimi ve "Testi Başlat"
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

    NavHost(navController = nav, startDestination = Route.Start.path) {
        composable(Route.Connection.path) {
            ConnectionScreen(
                state = connection,
                developerEnabled = developerEnabled,
                onSelectSource = controller::selectSource,
                onSelectDevice = { controller.selectDevice(it.address) },
                onScan = {
                    withBluetooth {
                        if (container.bleScanner.locationReady()) {
                            controller.startScan()
                        } else {
                            controller.reportProblem(ConnectionProblem.LOCATION_OFF)
                        }
                    }
                },
                onConnect = when {
                    connection.source == SourceKind.FAKE -> controller::connect
                    connection.selectedAddress == null -> null
                    else -> ({ withBluetooth(controller::connect) })
                },
                onDisconnect = controller::disconnect,
                onOpenAppSettings = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                },
                onOpenTaskSelect = { nav.open(Route.TaskSelect) },
                onOpenHistory = { nav.open(Route.History) },
                onOpenSettings = { nav.open(Route.Settings) },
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
                    link = connection.link,
                    batteryPct = connection.telemetry.batteryPct,
                    batteryMv = connection.telemetry.batteryMv,
                    tiltDeg = connection.telemetry.tiltDeg,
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
