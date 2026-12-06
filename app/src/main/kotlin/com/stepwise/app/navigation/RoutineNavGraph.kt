package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.routine.PlanWithRoutines
import com.stepwise.app.routine.RoutineEditorRoute
import com.stepwise.app.routine.RoutineRowLinks
import com.stepwise.app.routine.TodayWithRoutines

internal const val ROUTE_ROUTINE_CREATE = "routineCreate"

internal fun routineEditRoute(id: String): String = "routineEdit/${Uri.encode(id)}"

internal fun NavGraphBuilder.routineNavGraph(navController: NavHostController) {
    val back: () -> Unit = { navController.popBackStack() }
    val links =
        RoutineRowLinks(
            edit = { id -> navController.navigate(routineEditRoute(id)) },
            history = { id -> navController.navigate(compositionHistoryRoute(id)) },
        )
    composable(ROUTE_TODAY) {
        TodayWithRoutines(onSettings = { navController.navigate(ROUTE_SETTINGS) }, links = links)
    }
    composable(ROUTE_PLAN) { PlanWithRoutines(links = links) }
    compositionHistoryNavGraph(navController)
    composable(ROUTE_ROUTINE_CREATE) { RoutineEditorRoute(onBack = back) }
    composable(
        route = "routineEdit/{routineId}",
        arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
    ) { RoutineEditorRoute(onBack = back) }
}
