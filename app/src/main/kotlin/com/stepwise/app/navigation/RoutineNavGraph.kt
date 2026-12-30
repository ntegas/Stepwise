package com.stepwise.app.navigation

import android.content.Intent
import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.routine.PlanWithRoutines
import com.stepwise.app.routine.RoutineEditorRoute
import com.stepwise.app.routine.RoutineListRoute
import com.stepwise.app.routine.RoutineRowLinks
import com.stepwise.app.routine.TodayWithRoutines
import com.stepwise.feature.tasksinbox.TaskFormUiState
import com.stepwise.feature.widget.WIDGET_EXTRA_ROUTINE_DATE
import com.stepwise.feature.widget.WIDGET_EXTRA_ROUTINE_ID
import kotlinx.datetime.LocalDate

private const val ROUTE_ROUTINE_CREATE = "routineCreate"
internal const val ROUTE_ROUTINES = "routines"
private const val ARG_ACTION_TITLE = "actionTitle"
private const val ARG_ACTION_STEPS = "actionSteps"
private const val ARG_ROUTINE_GOAL_ID = "goalId"
private const val ARG_ROUTINE_PROJECT_ID = "projectId"
internal const val ARG_RETURN_TO = "returnTo"
private const val NO_RETURN_TO = -1

/** Joins carried-over step titles into one nav arg; a control char no title can contain, so no step needs escaping. */
internal const val ROUTINE_STEP_SEPARATOR = "\u001F"

/**
 * [returnTo] is the caller's own [androidx.navigation.NavDestination.id] (read from
 * `navController.previousBackStackEntry` at the `taskCreate` destination, right before this
 * route is navigated to - see `TasksSearchNavGraph.kt`'s `onScheduleSteps`) - NAVIGATION_FIX_PROMPTS.md
 * Block 2's "pass the transition's source explicitly through the whole path", so saving (or
 * opening the calendar from) the routine editor returns to whichever screen actually started
 * this chain (Goal Detail, Inbox, Action Lists, ...) instead of a hardcoded Today.
 */
internal fun routineCreateRoute(
    draft: TaskFormUiState,
    returnTo: Int?,
): String {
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
            // ADR-023 / NAVIGATION_FIX_PROMPTS.md Block 2: carried through so the Composition this
            // routine becomes can save them as a display-only Goal/List shortcut - see
            // RoutineEditorViewModel's own KDoc. TaskWeekdaysPicker.canStartStepSchedule() only
            // lets this button become reachable at all when one or both are set.
            draft.goalId?.let { add("$ARG_ROUTINE_GOAL_ID=${Uri.encode(it.value)}") }
            draft.projectId?.let { add("$ARG_ROUTINE_PROJECT_ID=${Uri.encode(it.value)}") }
            if (returnTo != null) add("$ARG_RETURN_TO=$returnTo")
        }
    return if (params.isEmpty()) ROUTE_ROUTINE_CREATE else "$ROUTE_ROUTINE_CREATE?${params.joinToString("&")}"
}

internal fun routineEditRoute(id: String): String = "routineEdit/${Uri.encode(id)}"

private const val ARG_DEEP_LINK_ROUTINE_ID = "routineId"
private const val ARG_DEEP_LINK_DATE = "date"
internal const val ROUTE_ROUTINE_DEEP_LINK = "routineOpen/{$ARG_DEEP_LINK_ROUTINE_ID}/{$ARG_DEEP_LINK_DATE}"

/**
 * Plan §3's own missing route: today, neither `compositionHistory/{compositionId}` (no date) nor
 * [ROUTE_PLAN]/[ROUTE_NEXT_WEEK] (no routine id) can name "this routine, on this date" - the
 * exact pair a tapped Widget routine card needs to resolve to, on stable identifiers.
 */
internal fun routineDeepLinkRoute(
    compositionId: String,
    date: LocalDate,
): String = "routineOpen/${Uri.encode(compositionId)}/$date"

/**
 * One tap on a Widget routine card's launch Intent (`:feature:widget`'s own
 * `WIDGET_EXTRA_ROUTINE_ID`/`WIDGET_EXTRA_ROUTINE_DATE`) - deliberately NOT a `data class`:
 * [MainActivity][com.stepwise.app.MainActivity] needs a *fresh* instance to compare unequal to
 * the previous one (by reference) every single time the user taps the widget again, even for the
 * exact same routine and date, so [StepwiseNavHost]'s own `LaunchedEffect(deepLinkRoutine)` keeps
 * firing on a repeat tap rather than silently no-opping on an unchanged value.
 */
internal class RoutineDeepLink(
    val compositionId: String,
    val date: LocalDate,
)

internal fun Intent.toRoutineDeepLink(): RoutineDeepLink? {
    val routineId = getStringExtra(WIDGET_EXTRA_ROUTINE_ID)
    val rawDate = getStringExtra(WIDGET_EXTRA_ROUTINE_DATE)
    val date = rawDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (routineId == null || date == null) return null
    return RoutineDeepLink(routineId, date)
}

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
    routineDeepLinkDestination(navController, links)
    // NAVIGATION_FIX_PROMPTS.md Block 4: opens on RoutineSummary.openDate via the same deep-link
    // route (routineDeepLinkRoute) a Widget tap already resolves to - a Routine found here lands
    // exactly where Today/Plan would actually show it next.
    composable(ROUTE_ROUTINES) {
        RoutineListRoute(
            onBack = { navController.popBackStack() },
            onOpen = { id, date -> navController.navigate(routineDeepLinkRoute(id, date)) },
        )
    }
    compositionHistoryNavGraph(navController)
    routineCreateDestination(navController)
    routineEditDestination(navController)
}

private fun NavGraphBuilder.routineDeepLinkDestination(
    navController: NavHostController,
    links: RoutineRowLinks,
) {
    composable(
        route = ROUTE_ROUTINE_DEEP_LINK,
        arguments =
            listOf(
                navArgument(ARG_DEEP_LINK_ROUTINE_ID) { type = NavType.StringType },
                navArgument(ARG_DEEP_LINK_DATE) { type = NavType.StringType },
            ),
    ) { entry ->
        val routineId = entry.arguments?.getString(ARG_DEEP_LINK_ROUTINE_ID).orEmpty()
        val rawDate = entry.arguments?.getString(ARG_DEEP_LINK_DATE)
        val date = rawDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        PlanWithRoutines(
            onSearchClick = { navController.navigate(ROUTE_SEARCH) },
            links = links,
            onInbox = { navController.navigate(ROUTE_INBOX) },
            onOpenTask = { id, occurrenceDate -> navController.navigate(taskEditRoute(id, occurrenceDate)) },
            openDate = date,
            expandRoutineId = routineId,
            modeSelector = {
                WorkModeSelector(calendar = true) {
                    navController.navigate(ROUTE_ACTION_LISTS) {
                        popUpTo(ROUTE_ROUTINE_DEEP_LINK) { inclusive = true }
                    }
                }
            },
        )
    }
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
                "&actionDate={actionDate}&actionTime={actionTime}&actionWeekdays={actionWeekdays}" +
                "&$ARG_ROUTINE_GOAL_ID={$ARG_ROUTINE_GOAL_ID}&$ARG_ROUTINE_PROJECT_ID={$ARG_ROUTINE_PROJECT_ID}" +
                "&$ARG_RETURN_TO={$ARG_RETURN_TO}",
        arguments =
            listOf(ARG_ACTION_TITLE, ARG_ACTION_STEPS, "actionDate", "actionTime", "actionWeekdays").map { key ->
                navArgument(key) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            } +
                listOf(ARG_ROUTINE_GOAL_ID, ARG_ROUTINE_PROJECT_ID).map { key ->
                    navArgument(key) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                } +
                navArgument(ARG_RETURN_TO) {
                    type = NavType.IntType
                    defaultValue = NO_RETURN_TO
                },
    ) { entry ->
        val returnTo = entry.arguments?.getInt(ARG_RETURN_TO)?.takeIf { it != NO_RETURN_TO }

        fun returnToSource() {
            val poppedToSource = returnTo != null && navController.popBackStack(returnTo, inclusive = false)
            if (!poppedToSource) {
                navController.popBackStack(ROUTE_TODAY, inclusive = false)
            }
        }
        RoutineEditorRoute(
            onBack = { navController.popBackStack() },
            onSaved = {
                if (navController.currentBackStackEntry == entry) {
                    returnToSource()
                }
            },
            onOpenCalendar = { opensNextWeek ->
                if (navController.currentBackStackEntry == entry) {
                    returnToSource()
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
