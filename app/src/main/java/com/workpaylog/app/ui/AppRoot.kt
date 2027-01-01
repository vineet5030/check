package com.workpaylog.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.workpaylog.app.R
import com.workpaylog.app.domain.WorkStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest

private enum class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int) {
    HOME("home", "होम", R.drawable.ic_home),
    PAY("pay", "पेमेंट", R.drawable.ic_qr),
    VISITS("visits", "भक्त", R.drawable.ic_people),
    HOURS("hours", "मेहनत", R.drawable.ic_chart),
    ME("me", "खाता", R.drawable.ic_me),
}

private fun dayRoute(date: LocalDate, status: WorkStatus = WorkStatus.FULL_DAY) = "day/${date.toEpochDay()}/${status.name}"
private fun visitRoute(id: Long, received: Boolean = false, amountMinor: Long = 0) = "visit/$id/$received/$amountMinor"

@Composable
fun AppRoot(viewModel: MainViewModel) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val locked by viewModel.locked.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize().background(Seva.screen), color = Color.Transparent, contentColor = Seva.ink) {
        val jobs = profiles
        when {
            jobs == null -> Unit
            jobs.isEmpty() -> ProfileScreen(profileId = 0, firstRun = true, onDone = {})
            locked -> LockScreen(viewModel::unlock)
            settings.appLock == null && phoneHasLock() -> LockOffer(viewModel::setAppLock)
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
                actionLabel = if (message.undo != null) "वापस लें / Undo" else null,
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.let(viewModel::delete)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Seva.ink,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (Tab.entries.any { it.route == route }) BottomBar(nav, route) },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            NavHost(nav, startDestination = Tab.HOME.route) {
                composable(Tab.HOME.route) {
                    HomeScreen(
                        viewModel,
                        onDay = { date, status -> nav.navigate(dayRoute(date, status)) },
                        onVisits = { nav.openTab(Tab.VISITS) },
                        onPay = { nav.openTab(Tab.PAY) },
                    )
                }
                composable(Tab.PAY.route) {
                    PayScreen(viewModel, onReceived = { nav.navigate(visitRoute(0, received = true, amountMinor = it)) })
                }
                composable(Tab.VISITS.route) { VisitsScreen(viewModel, onOpen = { nav.navigate(visitRoute(it)) }) }
                composable(Tab.HOURS.route) { HoursScreen(viewModel, onOpen = { nav.navigate(dayRoute(it)) }) }
                composable(Tab.ME.route) { MeScreen(viewModel, onEditJob = { nav.navigate("job/$it") }) }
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
                    "visit/{id}/{received}/{amount}",
                    arguments = listOf(
                        navArgument("id") { type = NavType.LongType },
                        navArgument("received") { type = NavType.BoolType },
                        navArgument("amount") { type = NavType.LongType },
                    ),
                ) { entry ->
                    VisitScreen(
                        id = entry.arguments!!.getLong("id"),
                        amountMinor = entry.arguments!!.getLong("amount"),
                        received = entry.arguments!!.getBoolean("received"),
                        onDone = { nav.popBackStack() },
                    )
                }
                composable("job/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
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

private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    NavigationBar(containerColor = Seva.bar) {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = { nav.openTab(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("tab-${tab.route}"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Seva.onGreen, indicatorColor = Seva.green, selectedTextColor = Seva.green,
                    unselectedIconColor = Seva.muted, unselectedTextColor = Seva.muted,
                ),
            )
        }
    }
}
