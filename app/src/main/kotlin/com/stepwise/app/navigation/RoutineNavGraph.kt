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
import com.stepwise.feature.tasksinbox.TaskFormUiState

private const val ROUTE_ROUTINE_CREATE = "routineCreate"
private const val ARG_ACTION_TITLE = "actionTitle"
private const val ARG_ACTION_STEPS = "actionSteps"

/** Joins carried-over step titles into one nav arg; a control char no title can contain, so no step needs escaping. */
internal const val ROUTINE_STEP_SEPARATOR = "\u001F"

internal fun routineCreateRoute(draft: TaskFormUiState): String {
    val title = draft.title
    val steps = draft.steps.map { it.title }
    val params =
        buildList {
            if (title.isNotBlank()) add("$ARG_ACTION_TITLE=${Uri.encode(title)}")
            if (draft.date.isNotBlank()) add("actionDate=${Uri.encode(draft.date)}")
            if (draft.time.isNotBlank()) add("actionTime=${Uri.encode(draft.time)}")
            val days = draft.repeatDays.joinToString(",") { it.name }
            if (days.isNotEmpty()) add("actionWeekdays=${Uri.encode(days)}")
            val joined =
                steps
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .joinToString(ROUTINE_STEP_SEPARATOR) { it.replace(ROUTINE_STEP_SEPARATOR, " ") }
            if (joined.isNotEmpty()) add("$ARG_ACTION_STEPS=${Uri.encode(joined)}")
        }
    return if (params.isEmpty()) ROUTE_ROUTINE_CREATE else "$ROUTE_ROUTINE_CREATE?${params.joinToString("&")}"
}

internal fun routineEditRoute(id: String): String = "routineEdit/${Uri.encode(id)}"

internal fun NavGraphBuilder.routineNavGraph(navController: NavHostController) {
    val links =
        RoutineRowLinks(
            edit = { id -> navController.navigate(routineEditRoute(id)) },
            history = { id -> navController.navigate(compositionHistoryRoute(id)) },
            // ADR-025 decision 4: reuses the existing Activity Detail route (StepwiseNavHost's
            // own "activityDetail/{activityId}") verbatim - same screen, same route, no new
            // Timer UI.
            activityDetail = { activityId -> navController.navigate("activityDetail/${Uri.encode(activityId)}") },
            timedActivityDetail = { activityId -> navController.navigate(routineTimedActivityRoute(activityId)) },
        )
    routineTodayDestination(navController, links)
    routinePlanDestinations(navController, links)
    compositionHistoryNavGraph(navController)
    routineCreateDestination(navController)
    routineEditDestination(navController)
}

private fun NavGraphBuilder.routineTodayDestination(
    navController: NavHostController,
    links: RoutineRowLinks,
) {
    composable(ROUTE_TODAY) {
        TodayWithRoutines(
            onWeeklyReview = { navController.navigate(ROUTE_WEEK_REVIEW) },
            onInbox = { navController.navigate(ROUTE_INBOX) },
            onOpenGoal = { navController.navigate("goalDetail/${Uri.encode(it)}") },
            onSettings = { navController.navigate(ROUTE_SETTINGS) },
            links = links,
            onOpenTask = { navController.navigate(taskEditRoute(it)) },
            onOpenActivity = links.activityDetail,
            onOpenHabit = { habitId -> navController.navigate("habitDetail/${Uri.encode(habitId)}") },
            onSearchClick = { navController.navigate(ROUTE_SEARCH) },
        )
    }
}

private fun NavGraphBuilder.routinePlanDestinations(
    navController: NavHostController,
    links: RoutineRowLinks,
) {
    for (destination in listOf(ROUTE_PLAN, ROUTE_NEXT_WEEK)) {
        composable(destination) {
            PlanWithRoutines(
                onSearchClick = { navController.navigate(ROUTE_SEARCH) },
                openNextWeek = destination == ROUTE_NEXT_WEEK,
                links = links,
                onInbox = { navController.navigate(ROUTE_INBOX) },
                onOpenTask = { id, occurrenceDate -> navController.navigate(taskEditRoute(id, occurrenceDate)) },
                modeSelector = {
                    WorkModeSelector(calendar = true) {
                        if (!navController.popBackStack(ACTION_LISTS_DESTINATION, inclusive = false)) {
                            navController.navigate(ROUTE_ACTION_LISTS) {
                                popUpTo(destination) { inclusive = true }
                            }
                        }
                    }
                },
            )
        }
    }
}

private fun NavGraphBuilder.routineCreateDestination(navController: NavHostController) {
    composable(
        route =
            "$ROUTE_ROUTINE_CREATE?$ARG_ACTION_TITLE={$ARG_ACTION_TITLE}&$ARG_ACTION_STEPS={$ARG_ACTION_STEPS}" +
                "&actionDate={actionDate}&actionTime={actionTime}&actionWeekdays={actionWeekdays}",
        arguments =
            listOf(ARG_ACTION_TITLE, ARG_ACTION_STEPS, "actionDate", "actionTime", "actionWeekdays").map { key ->
                navArgument(key) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            },
    ) { entry ->
        RoutineEditorRoute(
            onBack = { navController.popBackStack() },
            onSaved = {
                if (navController.currentBackStackEntry == entry) {
                    navController.popBackStack(ROUTE_TODAY, inclusive = false)
                }
            },
            onOpenCalendar = { opensNextWeek ->
                if (navController.currentBackStackEntry == entry) {
                    navController.popBackStack(ROUTE_TODAY, inclusive = false)
                    navController.navigate(if (opensNextWeek) ROUTE_NEXT_WEEK else ROUTE_PLAN)
                }
            },
        )
    }
}

private fun NavGraphBuilder.routineEditDestination(navController: NavHostController) {
    composable(
        route = "routineEdit/{routineId}",
        arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
    ) { RoutineEditorRoute(onBack = { navController.popBackStack() }) }
}
