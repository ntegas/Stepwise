package com.stepwise.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.stepwise.app.AppModel
import com.stepwise.app.design.colors
import com.stepwise.app.ui.calendar.CalendarPage
import com.stepwise.app.ui.deed.DeedPage
import com.stepwise.app.ui.deed.RunPage
import com.stepwise.app.ui.form.CreatePage
import com.stepwise.app.ui.form.EditPage
import com.stepwise.app.ui.goals.AreaPage
import com.stepwise.app.ui.goals.EditGoalPage
import com.stepwise.app.ui.goals.GoalForPage
import com.stepwise.app.ui.goals.GoalPage
import com.stepwise.app.ui.goals.GoalsPage
import com.stepwise.app.ui.goals.GoalsReachedPage
import com.stepwise.app.ui.lists.AllDeedsPage
import com.stepwise.app.ui.lists.CircleDayPage
import com.stepwise.app.ui.lists.CirclePage
import com.stepwise.app.ui.lists.ListPage
import com.stepwise.app.ui.lists.ListsPage
import com.stepwise.app.ui.lists.PickDeedsPage
import com.stepwise.app.ui.lists.UndatedPage
import com.stepwise.app.ui.past.HistoryPage
import com.stepwise.app.ui.past.PastPage
import com.stepwise.app.ui.search.SearchPage
import com.stepwise.app.ui.settings.ArchivePage
import com.stepwise.app.ui.settings.HowToMarkPage
import com.stepwise.app.ui.settings.HowToPage
import com.stepwise.app.ui.settings.SettingsPage
import com.stepwise.app.ui.settings.WelcomePages
import com.stepwise.app.ui.stats.StatsPage
import com.stepwise.app.ui.today.TodayPage

/** The whole app: a page and the panel with the four tabs under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Root(
    model: AppModel,
    start: Route = Route.Today,
    extra: @Composable () -> Unit = {},
) {
    val nav = rememberNavController()
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val go = remember(nav) { Go(nav) { tab = it } }
    val entry by nav.currentBackStackEntryAsState()
    // "Назад" can lead from one tab to another.
    Tab.entries.firstOrNull { entry?.destination?.hasRoute(it.route::class) == true }?.let { tab = it }
    SceneHost(model, go) {
        extra()
        val data = scene.data
        if (!data.settings.welcomed && data.items.isEmpty() && data.goals.isEmpty()) return@SceneHost WelcomePages()
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.back)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            Box(Modifier.weight(1f)) {
                NavHost(
                    nav,
                    startDestination = start,
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                ) { pages() }
                val door by model.door.collectAsStateWithLifecycle()
                LaunchedEffect(door) {
                    door?.let { go.enter(it, data) }
                    model.entered()
                }
            }
            if (WindowInsets.isImeVisible) {
                Box(Modifier.imePadding())
            } else {
                val isCreating = entry?.destination?.hasRoute(Route.Create::class) == true
                Box(Modifier.background(colors.card).navigationBarsPadding()) {
                    TabBar(tab.takeIf { !isCreating }, go::create) { go.tab(it) }
                }
            }
        }
    }
}

private fun NavGraphBuilder.pages() {
    composable<Route.Today> { TodayPage() }
    composable<Route.Calendar> { CalendarPage() }
    composable<Route.Lists> { ListsPage() }
    composable<Route.Goals> { GoalsPage() }
    composable<Route.GoalPage> { GoalPage(it.toRoute()) }
    composable<Route.EditGoal> { EditGoalPage(it.toRoute()) }
    composable<Route.GoalFor> { GoalForPage(it.toRoute()) }
    composable<Route.AreaPage> { AreaPage(it.toRoute()) }
    composable<Route.GoalsReached> { GoalsReachedPage() }
    composable<Route.History> { HistoryPage(it.toRoute()) }
    composable<Route.Statistics> { StatsPage() }
    composable<Route.Search> { SearchPage() }
    composable<Route.Settings> { SettingsPage() }
    composable<Route.Archive> { ArchivePage() }
    composable<Route.HowTo> { HowToPage() }
    composable<Route.HowToMark> { HowToMarkPage() }
    composable<Route.Create> { CreatePage(it.toRoute()) }
    composable<Route.Edit> { EditPage(it.toRoute()) }
    composable<Route.Deed> { DeedPage(it.toRoute()) }
    composable<Route.ItemList> { ListPage(it.toRoute()) }
    composable<Route.Circle> { CirclePage(it.toRoute()) }
    composable<Route.CircleDay> { CircleDayPage(it.toRoute()) }
    composable<Route.Undated> { UndatedPage() }
    composable<Route.AllDeeds> { AllDeedsPage() }
    composable<Route.PickDeeds> { PickDeedsPage(it.toRoute()) }
    composable<Route.Past> { PastPage(it.toRoute()) }
    composable<Route.Run> { RunPage(it.toRoute()) }
}
