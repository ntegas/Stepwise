package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.feature.vision.LifeAreaFormRoute
import com.stepwise.feature.vision.LifeAreaListRoute
import com.stepwise.feature.vision.VisionFormRoute

internal fun NavGraphBuilder.areaEditors(navController: NavHostController) {
    composable(ROUTE_LIFE_AREAS) {
        LifeAreaListRoute(
            onLifeAreaClick = { lifeAreaId -> navController.navigate("lifeAreaEdit/${lifeAreaId.value}") },
            onAddLifeAreaClick = { navController.navigate(ROUTE_LIFE_AREA_CREATE) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(ROUTE_LIFE_AREA_CREATE) {
        LifeAreaFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_LIFE_AREA_EDIT,
        arguments = listOf(navArgument(ARG_LIFE_AREA_ID) { type = NavType.StringType }),
    ) {
        LifeAreaFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(ROUTE_VISION_WHOLE_LIFE) {
        VisionFormRoute(
            onEditAreaVision = { navController.navigate("visionArea/${Uri.encode(it.value)}") },
            onSaved = { navController.popBackStack() },
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        route = ROUTE_VISION_AREA,
        arguments = listOf(navArgument(ARG_LIFE_AREA_ID) { type = NavType.StringType }),
    ) {
        VisionFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
}
