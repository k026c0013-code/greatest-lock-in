package io.github.k026c0013code.gli.presentation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.k026c0013code.gli.presentation.about.AboutScreen
import io.github.k026c0013code.gli.presentation.home.HomeScreen

object Routes {
    const val HOME = "home"
    const val ABOUT = "about"
}

@Composable
fun GliNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(onOpenAbout = { nav.navigate(Routes.ABOUT) })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { nav.popBackStack() })
        }
    }
}
