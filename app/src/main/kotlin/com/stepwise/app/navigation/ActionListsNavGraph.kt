package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.feature.tasksinbox.TaskListsRoute

internal const val ROUTE_ACTION_LISTS = "actionLists"
private const val LIST_ID = "listId"

internal fun NavGraphBuilder.actionListsNavGraph(navController: NavHostController) {
    composable(
        route = "$ROUTE_ACTION_LISTS?$LIST_ID={$LIST_ID}",
        arguments =
            listOf(
                navArgument(LIST_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) {
        TaskListsRoute(
            onBack = { navController.popBackStack() },
            onInbox = { navController.navigate(ROUTE_INBOX) },
            onList = { id -> navController.navigate("$ROUTE_ACTION_LISTS?$LIST_ID=${Uri.encode(id.value)}") },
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
