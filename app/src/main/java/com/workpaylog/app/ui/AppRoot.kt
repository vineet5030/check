package com.workpaylog.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    TODAY("today", "Today", Icons.Filled.CheckCircle),
    RECORDS("records", "Records", Icons.Filled.DateRange),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

private fun editorRoute(date: LocalDate, status: WorkStatus = WorkStatus.FULL_DAY) =
    "day/${date.toEpochDay()}/${status.name}"

@Composable
fun AppRoot(viewModel: MainViewModel) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize()) {
        when {
            profiles == null -> Unit
            profiles!!.isEmpty() -> ProfileScreen(profileId = 0, firstRun = true, onDone = {})
            else -> MainNavigation(viewModel)
        }
    }
}

@Composable
private fun MainNavigation(viewModel: MainViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    LaunchedEffect(viewModel) {
        viewModel.messageFlow.collectLatest { message ->
            val result = snackbar.showSnackbar(
                message.text,
                actionLabel = if (message.undo != null) "Undo" else null,
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.let(viewModel::delete)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (Tab.entries.any { it.route == route }) BottomBar(nav, route) },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            NavHost(nav, startDestination = Tab.TODAY.route) {
                composable(Tab.TODAY.route) {
                    TodayScreen(
                        viewModel,
                        onEdit = { date, status -> nav.navigate(editorRoute(date, status)) },
                    )
                }
                composable(Tab.RECORDS.route) {
                    RecordsScreen(viewModel, onOpen = { nav.navigate(editorRoute(it)) })
                }
                composable(Tab.SETTINGS.route) {
                    SettingsScreen(viewModel, onEditProfile = { nav.navigate("profile/$it") })
                }
                composable(
                    "day/{date}/{status}",
                    arguments = listOf(
                        navArgument("date") { type = NavType.LongType },
                        navArgument("status") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val profile by viewModel.profile.collectAsStateWithLifecycle()
                    profile?.let {
                        EditorScreen(
                            profileId = it.id,
                            date = LocalDate.ofEpochDay(entry.arguments!!.getLong("date")),
                            status = WorkStatus.valueOf(entry.arguments!!.getString("status")!!),
                            onClose = { nav.popBackStack() },
                            onSaved = { saved -> viewModel.onSaved(saved); nav.popBackStack() },
                            onDelete = { removed -> viewModel.delete(removed); nav.popBackStack() },
                        )
                    }
                }
                composable(
                    "profile/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    ProfileScreen(
                        profileId = entry.arguments!!.getLong("id"),
                        firstRun = false,
                        onDone = { nav.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
            )
        }
    }
}
