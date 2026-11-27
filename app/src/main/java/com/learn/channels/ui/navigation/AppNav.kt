package com.learn.channels.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.learn.channels.core.ChannelScenarios
import com.learn.channels.moderate.ui.ModerateScreen
import com.learn.channels.ui.launcher.LauncherScreen
import com.learn.channels.ui.simple.LabScreen

object Routes {
    const val LAUNCHER = "launcher"
    const val SIMPLE = "simple"
    const val MODERATE = "moderate"
}

@Composable
fun AppNav() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.LAUNCHER) {
        composable(Routes.LAUNCHER) {
            LauncherScreen(
                title = "Kotlin Channels Lab",
                simpleText = "13 experiments: rendezvous, capacities, conflated, close vs cancel, produce, fan-out/in, select, actor, receiveAsFlow, onUndeliveredElement.",
                moderateText = "Order pipeline: fan-out workers, back-pressure via capacity, actor ledger, one-shot UI events with Channel.",
                onSimple = { nav.navigate(Routes.SIMPLE) },
                onModerate = { nav.navigate(Routes.MODERATE) }
            )
        }
        composable(Routes.SIMPLE) {
            LabScreen(title = "Simple: Scenario Lab", scenarios = ChannelScenarios.all, onBack = { nav.popBackStack() })
        }
        composable(Routes.MODERATE) {
            ModerateScreen(onBack = { nav.popBackStack() })
        }
    }
}
