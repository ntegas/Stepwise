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

private const val ROUTE_ROUTINE_CREATE = "routineCreate"
private const val ARG_ACTION_TITLE = "actionTitle"

internal fun routineCreateRoute(title: String): String =
    if (title.isBlank()) ROUTE_ROUTINE_CREATE else "$ROUTE_ROUTINE_CREATE?$ARG_ACTION_TITLE=${Uri.encode(title)}"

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
        TodayWithRoutines(
            onWeeklyReview = { navController.navigate(ROUTE_WEEK_REVIEW) },
            onInbox = { navController.navigate(ROUTE_INBOX) },
            onOpenGoal = { navController.navigate("goalDetail/${Uri.encode(it)}") },
            onSettings = { navController.navigate(ROUTE_SETTINGS) },
            links = links,
            onOpenTask = openTask,
            onOpenActivity = links.activityDetail,
            onOpenHabit = { habitId -> navController.navigate("habitDetail/${Uri.encode(habitId)}") },
            onSearchClick = { navController.navigate(ROUTE_SEARCH) },
        )
    }
    for (destination in listOf(ROUTE_PLAN, ROUTE_NEXT_WEEK)) {
        composable(destination) {
            PlanWithRoutines(
                onSearchClick = { navController.navigate(ROUTE_SEARCH) },
                openNextWeek = destination == ROUTE_NEXT_WEEK,
                links = links,
                onInbox = { navController.navigate(ROUTE_INBOX) },
                onOpenTask = { id, occurrenceDate -> navController.navigate(taskEditRoute(id, occurrenceDate)) },
                onLists = { navController.navigate(ROUTE_ACTION_LISTS) },
            )
        }
    }
    compositionHistoryNavGraph(navController)
    composable(
        route = "$ROUTE_ROUTINE_CREATE?$ARG_ACTION_TITLE={$ARG_ACTION_TITLE}",
        arguments =
            listOf(
                navArgument(ARG_ACTION_TITLE) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
    ) { entry ->
        RoutineEditorRoute(
            onBack = back,
            onSaved = {
                if (navController.currentBackStackEntry == entry && navController.popBackStack()) {
                    navController.popBackStack()
                }
            },
        )
    }
    composable(
        route = "routineEdit/{routineId}",
        arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
    ) { RoutineEditorRoute(onBack = back) }
}
