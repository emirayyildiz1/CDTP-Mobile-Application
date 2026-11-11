package com.cdtp_project.first.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cdtp_project.first.AppContainer
import com.cdtp_project.first.devtools.DeveloperScreen
import com.cdtp_project.first.ui.screens.ConnectionScreen
import com.cdtp_project.first.ui.screens.HistoryScreen
import com.cdtp_project.first.ui.screens.LiveScreen
import com.cdtp_project.first.ui.screens.ResultScreen
import com.cdtp_project.first.ui.screens.SettingsScreen
import com.cdtp_project.first.ui.screens.TaskSelectScreen

@Composable
fun AppNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val developerEnabled by container.developerMode.enabled.collectAsState()

    NavHost(navController = nav, startDestination = Route.Start.path) {
        composable(Route.Connection.path) {
            ConnectionScreen(
                onOpenTaskSelect = { nav.open(Route.TaskSelect) },
                onOpenHistory = { nav.open(Route.History) },
                onOpenSettings = { nav.open(Route.Settings) },
            )
        }
        composable(Route.TaskSelect.path) {
            TaskSelectScreen(
                onBack = { nav.popBackStack() },
                onStartTest = { nav.open(Route.Live) },
            )
        }
        composable(Route.Live.path) {
            LiveScreen(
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
                onNewTest = { nav.popBackStack(Route.TaskSelect.path, inclusive = false) },
            )
        }
        composable(Route.History.path) {
            HistoryScreen(onBack = { nav.popBackStack() })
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
