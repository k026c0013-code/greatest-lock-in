package io.github.k026c0013code.gli.presentation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.k026c0013code.gli.AppContainer
import io.github.k026c0013code.gli.GliApplication
import io.github.k026c0013code.gli.presentation.about.AboutScreen
import io.github.k026c0013code.gli.presentation.history.HistoryScreen
import io.github.k026c0013code.gli.presentation.history.HistoryViewModel
import io.github.k026c0013code.gli.presentation.home.HomeScreen
import io.github.k026c0013code.gli.presentation.home.HomeViewModel
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditScreen
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditViewModel

object Routes {
    const val HOME = "home"
    const val ABOUT = "about"
    const val HISTORY = "history"
    const val SCHEDULE_EDIT = "schedule?id={id}"
    fun scheduleEdit(id: Long?) = if (id == null) "schedule" else "schedule?id=$id"
}

@Composable
private fun container(): AppContainer = (LocalContext.current.applicationContext as GliApplication).container

@Composable
fun GliNavHost() {
    val nav = rememberNavController()
    val c = container()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { HomeViewModel(c.scheduleRepository, c.settingsRepository, c.coordinator, c.timeSource) }
                },
            )
            val context = LocalContext.current
            HomeScreen(
                viewModel = vm,
                onAddSchedule = { nav.navigate(Routes.scheduleEdit(null)) },
                onEditSchedule = { nav.navigate(Routes.scheduleEdit(it)) },
                onOpenAbout = { nav.navigate(Routes.ABOUT) },
                onOpenHistory = { nav.navigate(Routes.HISTORY) },
                onOpenExactAlarmSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                    )
                },
                onOpenAccessibilitySettings = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            )
        }
        composable(
            Routes.SCHEDULE_EDIT,
            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
        ) { entry ->
            val id = entry.arguments?.getLong("id")?.takeIf { it != 0L }
            val vm: ScheduleEditViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ScheduleEditViewModel(id, c.scheduleRepository, c.scheduleEditor, c.timeSource) }
                },
            )
            ScheduleEditScreen(viewModel = vm, onDone = { nav.popBackStack() })
        }
        composable(Routes.HISTORY) {
            val vm: HistoryViewModel = viewModel(
                factory = viewModelFactory { initializer { HistoryViewModel(c.eventLogRepository) } },
            )
            HistoryScreen(viewModel = vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { nav.popBackStack() })
        }
    }
}
