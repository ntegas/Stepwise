package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.stepwise.feature.goals.ArchiveKind
import com.stepwise.feature.goals.ArchiveRoute

internal fun archiveDestination(
    kind: ArchiveKind,
    id: String,
): String {
    val key = Uri.encode(id)
    return when (kind) {
        ArchiveKind.GOAL -> "goalDetail/$key"
        ArchiveKind.PROJECT -> "projectEdit/$key"
        ArchiveKind.ACTIVITY -> "activityDetail/$key"
        ArchiveKind.HABIT -> "habitDetail/$key"
        ArchiveKind.TASK -> taskEditRoute(id)
        ArchiveKind.AREA -> "lifeAreaEdit/$key"
        ArchiveKind.ROUTINE -> "archiveRoutine/$key"
    }
}

// Split out alongside archiveDestination() rather than added to StepwiseNavHost.kt (detekt
// TooManyFunctions - DEV-025's own additions already pushed that file to its per-file threshold).
// ERR-006's library critique: a separate registration (not folded into activitiesNavGraph) so the
// Activities library's "Open archive" button can ask ArchiveRoute to call out an empty Activities
// group explicitly, while Settings' own ROUTE_ARCHIVE entry point keeps behaving as before.
internal fun NavGraphBuilder.activitiesArchiveDestination(navController: NavHostController) {
    composable(ROUTE_ARCHIVE_ACTIVITIES) {
        ArchiveRoute(
            onBack = { navController.popBackStack() },
            onOpen = { kind, id -> navController.navigate(archiveDestination(kind, id)) },
            focusKind = ArchiveKind.ACTIVITY,
        )
    }
}
