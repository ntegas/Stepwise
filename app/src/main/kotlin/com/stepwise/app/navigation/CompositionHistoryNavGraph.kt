package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.composition.CompositionHistoryRoute

internal fun compositionHistoryRoute(id: String): String = "compositionHistory/${Uri.encode(id)}"

internal fun NavGraphBuilder.compositionHistoryNavGraph(navController: NavHostController) {
    composable(
        route = "compositionHistory/{compositionId}",
        arguments = listOf(navArgument("compositionId") { type = NavType.StringType }),
    ) { CompositionHistoryRoute(onBack = { navController.popBackStack() }) }
}
