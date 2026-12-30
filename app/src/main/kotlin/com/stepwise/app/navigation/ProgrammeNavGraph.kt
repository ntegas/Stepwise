package com.stepwise.app.navigation

import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.stepwise.app.programme.ProgrammeEditorRoute
import com.stepwise.app.programme.ProgrammeListRoute

internal const val ROUTE_PROGRAMMES = "programmes"
internal const val ROUTE_PROGRAMME_CREATE = "programmeCreate"

internal fun programmeEditRoute(id: String): String = "programmeEdit/${Uri.encode(id)}"

/**
 * [routineNavGraph]'s own sibling for Programme (FB-W07): create/edit, same as Routine, plus
 * [ROUTE_PROGRAMMES], a management list Programme needs because its own defining feature is
 * on-demand access, which by design never puts it on a specific day - FB-W07 user-flow review,
 * CRITICAL: without this list, a created Programme had no screen anywhere that could find it
 * again. (This KDoc used to claim Routine never needed the equivalent, since every Routine child
 * used to be always scheduled and so always surfaced by Today/Plan - NAVIGATION_FIX_PROMPTS.md
 * Block 4 closes that same gap for Routine too, via `routineNavGraph`'s own `ROUTE_ROUTINES`: an
 * on-demand-only Routine, or one whose single occurrence has already passed, had exactly the same
 * "nothing finds it again" problem Programme did.) A Library/browse-by-life-area concept for
 * picking a Programme's own children still
 * lives inside [ProgrammeEditorRoute] itself, not here. Deliberately does not touch
 * [ROUTE_TODAY]/[ROUTE_PLAN] the way [routineNavGraph] does - Programme's Today/Plan agenda
 * projection is a later package (ROADMAP.md's FB-W09/P5-P6), not part of this one's own scoped
 * acceptance criteria (P1/P2/P4/P11).
 */
internal fun NavGraphBuilder.programmeNavGraph(navController: NavHostController) {
    val back: () -> Unit = { navController.popBackStack() }
    composable(ROUTE_PROGRAMMES) {
        ProgrammeListRoute(
            onBack = back,
            onCreate = { navController.navigate(ROUTE_PROGRAMME_CREATE) },
            onEdit = { id -> navController.navigate(programmeEditRoute(id)) },
            onHistory = { id -> navController.navigate(compositionHistoryRoute(id)) },
        )
    }
    composable(ROUTE_PROGRAMME_CREATE) { ProgrammeEditorRoute(onBack = back) }
    composable(
        route = "programmeEdit/{programmeId}",
        arguments = listOf(navArgument("programmeId") { type = NavType.StringType }),
    ) { ProgrammeEditorRoute(onBack = back) }
}
