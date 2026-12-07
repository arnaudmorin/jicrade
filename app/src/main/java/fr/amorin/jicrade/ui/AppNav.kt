package fr.amorin.jicrade.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import fr.amorin.jicrade.ui.alerts.AlertDetailScreen
import fr.amorin.jicrade.ui.alerts.AlertListScreen
import fr.amorin.jicrade.ui.oncall.MyShiftsScreen
import fr.amorin.jicrade.ui.oncall.OnCallScreen
import fr.amorin.jicrade.ui.oncall.OverridesScreen
import fr.amorin.jicrade.ui.oncall.RoutingScreen
import fr.amorin.jicrade.ui.oncall.ScheduleScreen
import fr.amorin.jicrade.ui.settings.SettingsScreen

object Routes {
    const val ALERTS = "alerts"
    const val ONCALL = "oncall"
    const val SETTINGS = "settings"
    const val ALERT = "alert/{id}"
    fun alert(id: String) = "alert/$id"
    const val SCHEDULE = "oncall/{id}"
    fun schedule(id: String) = "oncall/$id"
    const val OVERRIDES = "oncall/{id}/overrides"
    fun overrides(id: String) = "oncall/$id/overrides"
    const val MY_SHIFTS = "myshifts"
    const val ROUTING = "routing"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.ALERTS, "Alerts", Icons.Default.Notifications),
    Tab(Routes.ONCALL, "On-call", Icons.Default.Schedule),
    Tab(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)

@Composable
fun AppNav(navController: NavHostController) {
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBar = tabs.any { it.route == current }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = current == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Routes.ALERTS, modifier = Modifier.padding(padding)) {
            composable(Routes.ALERTS) { AlertListScreen(onOpenAlert = { navController.navigate(Routes.alert(it)) }) }
            composable(Routes.ONCALL) { OnCallScreen(onOpenSchedule = { navController.navigate(Routes.schedule(it)) }, onOpenMyShifts = { navController.navigate(Routes.MY_SHIFTS) }, onOpenRouting = { navController.navigate(Routes.ROUTING) }) }
            composable(Routes.ROUTING) { RoutingScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.MY_SHIFTS) { MyShiftsScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SCHEDULE, arguments = listOf(navArgument("id") { })) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                ScheduleScreen(onBack = { navController.popBackStack() }, onOpenOverrides = { navController.navigate(Routes.overrides(id)) })
            }
            composable(Routes.OVERRIDES, arguments = listOf(navArgument("id") { })) {
                OverridesScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(Routes.ALERT, arguments = listOf(navArgument("id") { })) {
                AlertDetailScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
