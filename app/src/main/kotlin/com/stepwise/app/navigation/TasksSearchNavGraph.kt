package com.stepwise.app.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.calendar.TaskCalendarViewModel
import com.stepwise.core.model.TaskId
import com.stepwise.feature.quickadd.QuickAddSheet
import com.stepwise.feature.quickadd.QuickAddType
import com.stepwise.feature.search.SearchResult
import com.stepwise.feature.search.SearchRoute
import com.stepwise.feature.tasksinbox.ActionEditorExtensions
import com.stepwise.feature.tasksinbox.TaskFormRoute
import com.stepwise.feature.tasksinbox.TaskFormViewModel
import com.stepwise.feature.tasksinbox.TaskInboxRoute
import kotlinx.datetime.LocalDate

private const val QUICK_DRAFT = "quickActionDraft"
private const val ARG_OCCURRENCE_DATE = "occurrenceDate"
internal const val ROUTE_LIST_SEARCH = "listSearch"
internal const val ROUTE_SEARCH_ACTIVITIES = "searchActivities"

internal fun NavHostController.openActionDraft(phrase: String) {
    navigate(ROUTE_TASK_CREATE)
    currentBackStackEntry?.savedStateHandle?.set(QUICK_DRAFT, phrase)
}

internal fun taskEditRoute(
    id: String,
    occurrenceDate: LocalDate? = null,
): String {
    val route = "taskEdit/${Uri.encode(id)}"
    return if (occurrenceDate == null) route else "$route?$ARG_OCCURRENCE_DATE=$occurrenceDate"
}

/**
 * DEV-025's Inbox/Task Create-Edit/Search routes, plus the global "+" FAB's own routing table -
 * split out of `StepwiseNavHost.kt` into this sibling file (the same fix
 * `GoalReadUseCaseModule`/`GoalWriteUseCaseModule` already established for an `object` crossing
 * detekt's function-count threshold, applied here to a file instead of a class) once adding
 * these pushed that file's top-level function count from 8 to 12 against its 11-function
 * `TooManyFunctions` limit. The route constants these functions need
 * ([ROUTE_INBOX]/[ROUTE_SEARCH]/[ROUTE_TASK_CREATE]/[ARG_TASK_ID]/[ROUTE_TASK_EDIT]/[ROUTE_GOAL_CREATE]) stay
 * declared in `StepwiseNavHost.kt` as `internal`, not `private`, so this file can see them -
 * Kotlin's top-level `private` is file-scoped, not package-scoped.
 */
internal fun NavGraphBuilder.tasksInboxNavGraph(navController: NavHostController) {
    actionListsNavGraph(navController)
    composable(ROUTE_INBOX) {
        TaskInboxRoute(
            onSearch = { navController.navigate(ROUTE_SEARCH) },
            onTaskClick = { taskId -> navController.navigate(taskEditRoute(taskId.value)) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        route = "$ROUTE_TASK_CREATE?$ARG_GOAL_ID={$ARG_GOAL_ID}&$ARG_OPTION={$ARG_OPTION}",
        arguments =
            listOf(
                navArgument(ARG_OPTION) {
                    type = NavType.StringType
                    defaultValue = ActionOption.NONE.name
                },
                navArgument(ARG_GOAL_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { entry ->
        val fromGoal = entry.arguments?.getString(ARG_GOAL_ID) != null
        val editor = hiltViewModel<TaskFormViewModel>(entry)
        LaunchedEffect(entry) {
            entry.savedStateHandle.remove<String>(QUICK_DRAFT)?.let(editor::onTitleChanged)
        }
        val initial = entry.arguments?.getString(ARG_OPTION)
        TaskFormRoute(
            extensions = if (fromGoal) ActionEditorExtensions() else actionExtensions(initial, navController),
            viewModel = editor,
            onSaved = { navController.popBackStack() },
            onBack = { navController.popBackStack() },
            onScheduleSteps = { draft ->
                // NAVIGATION_FIX_PROMPTS.md Block 2: the entry right below `taskCreate` on the
                // back stack is always whichever screen actually started this chain (Inbox,
                // Action Lists, a Goal's own "+" - every caller does a plain forward `navigate`,
                // never a `popUpTo` that would collapse it away) - see routineCreateRoute's KDoc.
                val returnTo = navController.previousBackStackEntry?.destination?.id
                navController.navigate(routineCreateRoute(draft, returnTo))
            },
            onSavedWithoutDate = {
                navController.popBackStack()
                if (!fromGoal && navController.currentDestination?.route != ROUTE_INBOX) {
                    navController.navigate(ROUTE_INBOX)
                }
            },
        )
    }
    taskEditor(navController)
}

private fun NavGraphBuilder.taskEditor(navController: NavHostController) {
    composable(
        route = "$ROUTE_TASK_EDIT?$ARG_OCCURRENCE_DATE={$ARG_OCCURRENCE_DATE}",
        arguments =
            listOf(
                navArgument(ARG_TASK_ID) { type = NavType.StringType },
                navArgument(ARG_OCCURRENCE_DATE) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { entry ->
        val calendar: TaskCalendarViewModel = hiltViewModel()
        val task = TaskId(checkNotNull(entry.arguments?.getString(ARG_TASK_ID)))
        DisposableEffect(task) {
            calendar.beginTaskEdit(task)
            onDispose { calendar.endTaskEdit(task) }
        }
        TaskFormRoute(
            onSaved = { calendar.afterTaskSave(task) { navController.popBackStack() } },
            onBack = { navController.popBackStack() },
        )
    }
}

internal fun NavGraphBuilder.searchNavGraph(navController: NavHostController) {
    composable(ROUTE_SEARCH) {
        SearchRoute(
            onResultClick = { result -> navController.navigate(routeForSearchResult(result)) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        ROUTE_LIST_SEARCH,
        arguments = listOf(navArgument("listSearch") { defaultValue = true }),
    ) {
        SearchRoute(
            listSearch = true,
            onResultClick = { result ->
                val route =
                    if (result is SearchResult.ProjectResult) {
                        actionListRoute(result.id)
                    } else {
                        routeForSearchResult(result)
                    }
                navController.navigate(route)
            },
            onBack = { navController.popBackStack() },
        )
    }
    // ERR-006's library critique: the Activities library's own search button must search active
    // activities only, not the leaking-archived-items default Search gives every other caller.
    composable(
        ROUTE_SEARCH_ACTIVITIES,
        arguments = listOf(navArgument("activitiesOnly") { defaultValue = true }),
    ) {
        SearchRoute(
            activitiesOnly = true,
            onResultClick = { result -> navController.navigate(routeForSearchResult(result)) },
            onBack = { navController.popBackStack() },
        )
    }
}

private fun routeForSearchResult(result: SearchResult): String =
    when (result) {
        is SearchResult.GoalResult -> "goalDetail/${result.id.value}"
        is SearchResult.ActivityResult -> "activityDetail/${result.id.value}"
        is SearchResult.HabitResult -> "habitDetail/${result.id.value}"
        is SearchResult.ProjectResult -> "projectEdit/${result.id.value}"
        is SearchResult.TaskResult -> taskEditRoute(result.id.value)
    }

internal fun routeForQuickAddType(type: QuickAddType): String =
    when (type) {
        QuickAddType.TASK -> ROUTE_TASK_CREATE
        QuickAddType.GOAL -> ROUTE_GOAL_CREATE
    }

@Composable
internal fun ActionMenu(
    navController: NavHostController,
    close: () -> Unit,
) {
    QuickAddSheet(
        onPhrase = { phrase ->
            close()
            navController.openActionDraft(phrase)
        },
        onTypeSelected = { type ->
            close()
            navController.navigate(routeForQuickAddType(type))
        },
        onDismiss = close,
    )
}
