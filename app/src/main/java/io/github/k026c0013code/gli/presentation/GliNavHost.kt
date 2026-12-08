package io.github.k026c0013code.gli.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.k026c0013code.gli.AppContainer
import io.github.k026c0013code.gli.GliApplication
import io.github.k026c0013code.gli.presentation.common.SystemIntents
import io.github.k026c0013code.gli.presentation.common.allowedAppLabels
import io.github.k026c0013code.gli.presentation.history.HistoryScreen
import io.github.k026c0013code.gli.presentation.history.HistoryViewModel
import io.github.k026c0013code.gli.presentation.home.HomeScreen
import io.github.k026c0013code.gli.presentation.home.HomeViewModel
import io.github.k026c0013code.gli.presentation.onboarding.OnboardingScreen
import io.github.k026c0013code.gli.presentation.onboarding.OnboardingViewModel
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditScreen
import io.github.k026c0013code.gli.presentation.schedule.ScheduleEditViewModel
import io.github.k026c0013code.gli.presentation.settings.SettingsScreen
import io.github.k026c0013code.gli.presentation.settings.SettingsViewModel
import kotlinx.coroutines.flow.map

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val HISTORY = "history"
    const val SCHEDULE_EDIT = "schedule?id={id}"
    fun scheduleEdit(id: Long?) = if (id == null) "schedule" else "schedule?id=$id"
}

@Composable
private fun container(): AppContainer = (LocalContext.current.applicationContext as GliApplication).container

@Composable
fun GliNavHost() {
    val c = container()
    // After a reinstall, restore the baked-in schedules first (ADR-017); it marks onboarding done when it applies.
    val seedChecked by produceState(false) {
        c.presetSeeder.seedIfFreshInstall()
        value = true
    }
    // Wait for the stored flag so the first screen is right (no flash of the wrong screen).
    val onboarded by remember { c.settingsRepository.settings.map { it.onboardingCompleted } }.collectAsState(initial = null)
    val start = when (if (seedChecked) onboarded else null) {
        null -> {
            Box(Modifier.fillMaxSize())
            return
        }
        true -> Routes.HOME
        false -> Routes.ONBOARDING
    }
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            val vm: OnboardingViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { OnboardingViewModel(c.scheduleRepository, c.settingsRepository, c.coordinator) }
                },
            )
            val ctx = LocalContext.current
            OnboardingScreen(
                viewModel = vm,
                allowedApps = remember { allowedAppLabels(ctx, c.exemptResolver) },
                onAddSchedule = { nav.navigate(Routes.scheduleEdit(null)) },
                onFinished = { nav.goHomeClearing() },
            )
        }
        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { HomeViewModel(c.scheduleRepository, c.settingsRepository, c.coordinator, c.timeSource) }
                },
            )
            val ctx = LocalContext.current
            HomeScreen(
                viewModel = vm,
                onAddSchedule = { nav.navigate(Routes.scheduleEdit(null)) },
                onEditSchedule = { nav.navigate(Routes.scheduleEdit(it)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenHistory = { nav.navigate(Routes.HISTORY) },
                onOpenSetup = { nav.navigate(Routes.ONBOARDING) },
                onOpenExactAlarmSettings = { SystemIntents.open(ctx, SystemIntents.exactAlarm(ctx)) },
                onOpenAccessibilitySettings = { SystemIntents.open(ctx, SystemIntents.accessibility()) },
                onOpenOverlaySettings = { SystemIntents.open(ctx, SystemIntents.overlay(ctx)) },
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
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(
                factory = viewModelFactory { initializer { SettingsViewModel(c.dataReset, c.scheduleEditor) } },
            )
            val ctx = LocalContext.current
            SettingsScreen(
                viewModel = vm,
                allowedApps = remember { allowedAppLabels(ctx, c.exemptResolver) },
                autoRecoveryEnabled = remember { c.standardRestriction.canSelfHeal() },
                onBack = { nav.popBackStack() },
                onRedoSetup = { nav.navigate(Routes.ONBOARDING) },
                onAllDataCleared = { nav.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } } },
            )
        }
    }
}

/** From first-run onboarding there is no home below; from "redo setup" there is. Either way end on one home. */
private fun NavHostController.goHomeClearing() {
    if (!popBackStack(Routes.HOME, inclusive = false)) {
        navigate(Routes.HOME) { popUpTo(0) { inclusive = true } }
    }
}
