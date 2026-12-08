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
    val openTask: (String) -> Unit = { navController.navigate(taskEditRoute(it)) }
    val links =
        RoutineRowLinks(
            edit = { id -> navController.navigate(routineEditRoute(id)) },
            history = { id -> navController.navigate(compositionHistoryRoute(id)) },
            // ADR-025 decision 4: reuses the existing Activity Detail route (StepwiseNavHost's
            // own "activityDetail/{activityId}") verbatim - same screen, same route, no new
            // Timer UI.
            activityDetail = { activityId -> navController.navigate("activityDetail/${Uri.encode(activityId)}") },
        )
    composable(ROUTE_TODAY) {
        TodayWithRoutines(onSettings = { navController.navigate(ROUTE_SETTINGS) }, links = links, onOpenTask = openTask)
    }
    composable(ROUTE_PLAN) {
        PlanWithRoutines(links = links, onInbox = { navController.navigate(ROUTE_INBOX) }, onOpenTask = openTask)
    }
    compositionHistoryNavGraph(navController)
    composable(ROUTE_ROUTINE_CREATE) { RoutineEditorRoute(onBack = back) }
    composable(
        route = "routineEdit/{routineId}",
        arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
    ) { RoutineEditorRoute(onBack = back) }
}
