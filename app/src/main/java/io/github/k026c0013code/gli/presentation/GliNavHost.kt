package io.github.k026c0013code.gli.presentation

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
import io.github.k026c0013code.gli.presentation.home.HomeScreen
import io.github.k026c0013code.gli.presentation.home.HomeViewModel
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditScreen
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditViewModel

object Routes {
    const val HOME = "home"
    const val ABOUT = "about"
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
                factory = viewModelFactory { initializer { HomeViewModel(c.scheduleRepository, c.timeSource) } },
            )
            HomeScreen(
                viewModel = vm,
                onAddSchedule = { nav.navigate(Routes.scheduleEdit(null)) },
                onEditSchedule = { nav.navigate(Routes.scheduleEdit(it)) },
                onOpenAbout = { nav.navigate(Routes.ABOUT) },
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
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { nav.popBackStack() })
        }
    }
}
