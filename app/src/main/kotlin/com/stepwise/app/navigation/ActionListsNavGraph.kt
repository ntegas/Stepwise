package com.stepwise.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ProjectId
import com.stepwise.feature.tasksinbox.TaskListsRoute

internal const val ROUTE_ACTION_LISTS = "actionLists"
private const val LIST_ID = "listId"
internal const val ACTION_LISTS_DESTINATION = "$ROUTE_ACTION_LISTS?$LIST_ID={$LIST_ID}"

internal fun actionListRoute(id: ProjectId): String = "$ROUTE_ACTION_LISTS?$LIST_ID=${Uri.encode(id.value)}"

internal fun NavGraphBuilder.actionListsNavGraph(navController: NavHostController) {
    composable(
        route = ACTION_LISTS_DESTINATION,
        arguments =
            listOf(
                navArgument(LIST_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { entry ->
        val index = entry.arguments?.getString(LIST_ID) == null
        TaskListsRoute(
            onBack = { navController.popBackStack() },
            onInbox = { navController.navigate(ROUTE_INBOX) },
            onList = { id -> navController.navigate(actionListRoute(id)) },
            onSearch = { navController.navigate(ROUTE_LIST_SEARCH) },
            sectionTitle = if (index) stringResource(R.string.nav_tab_plan) else null,
            modeSelector = {
                if (index) WorkModeSelector(calendar = false) { navController.navigate(ROUTE_PLAN) }
            },
            onTask = { id -> navController.navigate(taskEditRoute(id.value)) },
            onToday = {
                navController.navigate(ROUTE_TODAY) {
                    popUpTo(ROUTE_TODAY) { inclusive = false }
                    launchSingleTop = true
                }
            },
        )
    }
}

@Composable
internal fun WorkModeSelector(
    calendar: Boolean,
    changeMode: () -> Unit,
) {
    val lists = stringResource(R.string.work_mode_lists)
    val calendarLabel = stringResource(R.string.work_mode_calendar)
    StepwiseSegmentedControl(
        options = listOf(false, true),
        selected = calendar,
        optionLabel = { if (it) calendarLabel else lists },
        onSelectedChange = { if (it != calendar) changeMode() },
        modifier = Modifier.padding(horizontal = StepwiseSpacing.medium),
    )
}
