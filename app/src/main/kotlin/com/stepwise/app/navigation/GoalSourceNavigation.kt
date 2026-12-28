package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Session
import com.stepwise.feature.goals.GoalSourceLinks

internal const val EDIT_SESSION = "editSessionId"

internal fun detailArguments(key: String) =
    listOf(
        navArgument(key) { type = NavType.StringType },
        navArgument(EDIT_SESSION) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
    )

internal fun NavHostController.editFromHistory(session: Session) {
    val route =
        when (session.sourceType) {
            ExecutableKind.ACTIVITY -> "activityDetail"
            ExecutableKind.HABIT -> "habitDetail"
            ExecutableKind.TASK -> return
        }
    navigate("$route/${Uri.encode(session.sourceId)}?$EDIT_SESSION=${Uri.encode(session.id.value)}")
}

internal fun NavHostController.goalLinks() =
    GoalSourceLinks(
        open = { row ->
            val route =
                when (row.kind) {
                    ExecutableKind.ACTIVITY -> "activityDetail/${Uri.encode(row.id)}"
                    ExecutableKind.HABIT -> "habitDetail/${Uri.encode(row.id)}"
                    ExecutableKind.TASK -> taskEditRoute(row.id)
                }
            navigate(route)
        },
        history = { row -> navigate("history/${row.kind.name}/${Uri.encode(row.id)}?title=${Uri.encode(row.title)}") },
        addTask = { navigate("$ROUTE_TASK_CREATE?$ARG_GOAL_ID=${Uri.encode(it.value)}") },
    )
