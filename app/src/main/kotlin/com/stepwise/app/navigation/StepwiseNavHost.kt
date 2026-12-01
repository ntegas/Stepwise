package com.stepwise.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseBottomNavigation
import com.stepwise.core.designsystem.component.StepwiseNavigationItem
import com.stepwise.core.model.GoalId
import com.stepwise.feature.activities.ActivitiesRoute
import com.stepwise.feature.activities.ActivityDetailRoute
import com.stepwise.feature.activities.ActivityFormRoute
import com.stepwise.feature.activities.HabitDetailRoute
import com.stepwise.feature.activities.HabitFormRoute
import com.stepwise.feature.activities.HabitsRoute
import com.stepwise.feature.goals.GoalDetailRoute
import com.stepwise.feature.goals.GoalFormRoute
import com.stepwise.feature.goals.GoalsRoute
import com.stepwise.feature.goals.ProjectFormRoute
import com.stepwise.feature.goals.ProjectListRoute
import com.stepwise.feature.onboardingauth.SignInRoute
import com.stepwise.feature.plan.PlanRoute
import com.stepwise.feature.progress.HistoryRoute
import com.stepwise.feature.progress.ProgressRoute
import com.stepwise.feature.quickadd.QuickAddSheet
import com.stepwise.feature.quickadd.QuickAddType
import com.stepwise.feature.search.SearchResult
import com.stepwise.feature.search.SearchRoute
import com.stepwise.feature.tasksinbox.TaskFormRoute
import com.stepwise.feature.tasksinbox.TaskInboxRoute
import com.stepwise.feature.today.TodayRoute
import com.stepwise.feature.vision.LifeAreaFormRoute
import com.stepwise.feature.vision.LifeAreaListRoute
import com.stepwise.feature.vision.LifePlanRoute
import com.stepwise.feature.vision.VisionFormRoute

private const val ROUTE_SIGN_IN = "signIn"
private const val ROUTE_TODAY = "today"
private const val ROUTE_GOALS = "goals"
private const val ROUTE_PLAN = "plan"
private const val ROUTE_GOAL_CREATE = "goalCreate"
private const val ARG_GOAL_ID = "goalId"
private const val ROUTE_GOAL_DETAIL = "goalDetail/{$ARG_GOAL_ID}"
private const val ROUTE_GOAL_EDIT = "goalEdit/{$ARG_GOAL_ID}"

// DEV-018: reached from the Goals tab, not tabs themselves - see GoalsListScreen's own
// "Manage" row KDoc for why Activities/Habits have no bottom-nav tab of their own.
private const val ROUTE_ACTIVITIES = "activities"
private const val ROUTE_ACTIVITY_CREATE = "activityCreate"
private const val ARG_ACTIVITY_ID = "activityId"
private const val ROUTE_ACTIVITY_DETAIL = "activityDetail/{$ARG_ACTIVITY_ID}"
private const val ROUTE_ACTIVITY_EDIT = "activityEdit/{$ARG_ACTIVITY_ID}"
private const val ROUTE_HABITS = "habits"
private const val ROUTE_HABIT_CREATE = "habitCreate"
private const val ARG_HABIT_ID = "habitId"
private const val ROUTE_HABIT_DETAIL = "habitDetail/{$ARG_HABIT_ID}"
private const val ROUTE_HABIT_EDIT = "habitEdit/{$ARG_HABIT_ID}"

// DEV-021: reached from the Goals tab's own ManageRow, not a tab itself - same reasoning as
// Activities/Habits above (/PRODUCT_CANON.md's "no separate main tab per internal entity", and
// the Life Plan's own "reviewed occasionally, not daily" framing).
private const val ROUTE_LIFE_PLAN = "lifePlan"
private const val ROUTE_LIFE_AREAS = "lifeAreas"
private const val ROUTE_LIFE_AREA_CREATE = "lifeAreaCreate"
private const val ARG_LIFE_AREA_ID = "lifeAreaId"
private const val ROUTE_LIFE_AREA_EDIT = "lifeAreaEdit/{$ARG_LIFE_AREA_ID}"
private const val ROUTE_VISION_WHOLE_LIFE = "visionWholeLife"
private const val ROUTE_VISION_AREA = "visionArea/{$ARG_LIFE_AREA_ID}"

// DEV-023: reached from the Goals tab's own ManageRow, not a tab itself - same reasoning as
// Activities/Habits/Life Plan above.
private const val ROUTE_PROJECTS = "projects"
private const val ROUTE_PROJECT_CREATE = "projectCreate"
private const val ARG_PROJECT_ID = "projectId"
private const val ROUTE_PROJECT_EDIT = "projectEdit/{$ARG_PROJECT_ID}"

// DEV-024: Progress is the 4th primary tab (PRODUCT_CANON.md #70/#72); History is reached only
// by drilling down from a Progress row, never from a tab of its own - no unfiltered "every
// Session" route is registered because nothing in this pass calls one (DEV-024 architecture
// review, LOW: a route with zero callers is the same "no speculative infrastructure ahead of a
// real consumer" concern this project already watches for elsewhere).
private const val ROUTE_PROGRESS = "progress"
private const val ARG_HISTORY_SOURCE_TYPE = "sourceType"
private const val ARG_HISTORY_SOURCE_ID = "sourceId"
private const val ARG_HISTORY_SOURCE_TITLE = "title"
private const val ROUTE_HISTORY_FOR_SOURCE =
    "history/{$ARG_HISTORY_SOURCE_TYPE}/{$ARG_HISTORY_SOURCE_ID}?$ARG_HISTORY_SOURCE_TITLE={$ARG_HISTORY_SOURCE_TITLE}"

// DEV-025: reached from the Goals tab's own ManageRow (Inbox/Search) and from the global "+"
// FAB below (Task Create/Edit) - none of these four are tabs themselves, same reasoning as
// Activities/Habits/Life Plan/Projects above.
private const val ROUTE_INBOX = "inbox"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_TASK_CREATE = "taskCreate"
private const val ARG_TASK_ID = "taskId"
private const val ROUTE_TASK_EDIT = "taskEdit/{$ARG_TASK_ID}"

private val TAB_ROUTES = setOf(ROUTE_TODAY, ROUTE_GOALS, ROUTE_PLAN, ROUTE_PROGRESS)

/**
 * `/ROADMAP.md` DEV-017 grows this graph from DEV-016's Today/Goals shape into Today/Goals/Plan
 * as sibling tabs under one [StepwiseBottomNavigation]; DEV-024 completes the set with Progress,
 * the 4th tab `/PRODUCT_CANON.md` §70 names. The bottom bar is hidden below [TAB_ROUTES] — Goal/
 * Activity/Habit Detail/Create/Edit (DEV-018 adds the latter two, reached from the Goals tab per
 * `/PRODUCT_CANON.md`'s "no separate main tab per internal entity") are destinations reached
 * *from* a tab, not tabs themselves. [SessionViewModel] remains the single source of truth for
 * Sign In vs. authenticated.
 */
@Composable
fun StepwiseNavHost(sessionViewModel: SessionViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val userId by sessionViewModel.userId.collectAsStateWithLifecycle()

    LaunchedEffect(userId) {
        val destination = if (userId != null) ROUTE_TODAY else ROUTE_SIGN_IN
        navController.navigate(destination) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    val currentRoute =
        navController
            .currentBackStackEntryAsState()
            .value
            ?.destination
            ?.route

    var showQuickAdd by remember { mutableStateOf(false) }

    Scaffold(
        bottomBar = {
            if (currentRoute in TAB_ROUTES) {
                StepwiseTabBar(navController = navController, currentRoute = currentRoute)
            }
        },
        floatingActionButton = {
            // DEV-025: the global "+" (/PRODUCT_CANON.md §36) - only on the primary tabs, the
            // same surface StepwiseTabBar itself is limited to, not on Sign In or a drilled-down
            // destination that already has its own, more specific FAB (Goals' own "+", for one).
            if (currentRoute in TAB_ROUTES) {
                FloatingActionButton(onClick = { showQuickAdd = true }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.quick_add_content_description),
                    )
                }
            }
        },
    ) { padding ->
        StepwiseNavGraph(
            navController = navController,
            modifier = if (currentRoute in TAB_ROUTES) Modifier.padding(padding) else Modifier,
        )
    }

    if (showQuickAdd) {
        QuickAddSheet(
            onTypeSelected = { type ->
                showQuickAdd = false
                navController.navigate(routeForQuickAddType(type))
            },
            onDismiss = { showQuickAdd = false },
        )
    }
}

private fun routeForQuickAddType(type: QuickAddType): String =
    when (type) {
        QuickAddType.TASK -> ROUTE_TASK_CREATE
        QuickAddType.GOAL -> ROUTE_GOAL_CREATE
        QuickAddType.ACTIVITY -> ROUTE_ACTIVITY_CREATE
        QuickAddType.HABIT -> ROUTE_HABIT_CREATE
        QuickAddType.PROJECT -> ROUTE_PROJECT_CREATE
    }

@Composable
private fun StepwiseTabBar(
    navController: NavController,
    currentRoute: String?,
) {
    StepwiseBottomNavigation(
        items =
            listOf(
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_today),
                    icon = Icons.Filled.Home,
                    iconContentDescription = stringResource(R.string.nav_tab_today_content_description),
                    selected = currentRoute == ROUTE_TODAY,
                    onClick = { navController.navigateToTab(ROUTE_TODAY) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_goals),
                    icon = Icons.Filled.List,
                    iconContentDescription = stringResource(R.string.nav_tab_goals_content_description),
                    selected = currentRoute == ROUTE_GOALS,
                    onClick = { navController.navigateToTab(ROUTE_GOALS) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_plan),
                    icon = Icons.Filled.DateRange,
                    iconContentDescription = stringResource(R.string.nav_tab_plan_content_description),
                    selected = currentRoute == ROUTE_PLAN,
                    onClick = { navController.navigateToTab(ROUTE_PLAN) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_progress),
                    icon = Icons.Filled.CheckCircle,
                    iconContentDescription = stringResource(R.string.nav_tab_progress_content_description),
                    selected = currentRoute == ROUTE_PROGRESS,
                    onClick = { navController.navigateToTab(ROUTE_PROGRESS) },
                ),
            ),
    )
}

@Composable
private fun StepwiseNavGraph(
    navController: NavHostController,
    modifier: Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_SIGN_IN,
        modifier = modifier,
    ) {
        composable(ROUTE_SIGN_IN) { SignInRoute() }
        composable(ROUTE_TODAY) { TodayRoute() }
        composable(ROUTE_PLAN) { PlanRoute() }
        composable(ROUTE_GOALS) {
            GoalsRoute(
                onGoalClick = { goalId -> navController.navigate("goalDetail/${goalId.value}") },
                onAddGoalClick = { navController.navigate(ROUTE_GOAL_CREATE) },
                onActivitiesClick = { navController.navigate(ROUTE_ACTIVITIES) },
                onHabitsClick = { navController.navigate(ROUTE_HABITS) },
                onLifePlanClick = { navController.navigate(ROUTE_LIFE_PLAN) },
                onProjectsClick = { navController.navigate(ROUTE_PROJECTS) },
                onInboxClick = { navController.navigate(ROUTE_INBOX) },
                onSearchClick = { navController.navigate(ROUTE_SEARCH) },
            )
        }
        composable(ROUTE_GOAL_CREATE) {
            GoalFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }
        composable(
            route = ROUTE_GOAL_EDIT,
            arguments = listOf(navArgument(ARG_GOAL_ID) { type = NavType.StringType }),
        ) {
            GoalFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }
        composable(
            route = ROUTE_GOAL_DETAIL,
            arguments = listOf(navArgument(ARG_GOAL_ID) { type = NavType.StringType }),
        ) {
            GoalDetailRoute(
                onEditClick = { goalId: GoalId -> navController.navigate("goalEdit/${goalId.value}") },
                onBack = { navController.popBackStack() },
            )
        }
        composable(ROUTE_PROGRESS) {
            ProgressRoute(
                onGoalClick = { goalId -> navController.navigate("goalDetail/${goalId.value}") },
                onSourceClick = { sourceType, sourceId, title ->
                    navController.navigate("history/${sourceType.name}/$sourceId?title=${Uri.encode(title)}")
                },
            )
        }
        activitiesNavGraph(navController)
        visionNavGraph(navController)
        projectsNavGraph(navController)
        progressNavGraph(navController)
        tasksInboxNavGraph(navController)
        searchNavGraph(navController)
    }
}

// DEV-025: Inbox + Task Create/Edit routes, split out the same way projectsNavGraph/
// progressNavGraph were (detekt LongMethod on StepwiseNavGraph itself).
private fun NavGraphBuilder.tasksInboxNavGraph(navController: NavHostController) {
    composable(ROUTE_INBOX) {
        TaskInboxRoute(
            onTaskClick = { taskId -> navController.navigate("taskEdit/${taskId.value}") },
            onAddTaskClick = { navController.navigate(ROUTE_TASK_CREATE) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(ROUTE_TASK_CREATE) {
        TaskFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_TASK_EDIT,
        arguments = listOf(navArgument(ARG_TASK_ID) { type = NavType.StringType }),
    ) {
        TaskFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
}

// DEV-025: Global Search's one route, split out the same way tasksInboxNavGraph was.
private fun NavGraphBuilder.searchNavGraph(navController: NavHostController) {
    composable(ROUTE_SEARCH) {
        SearchRoute(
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
        is SearchResult.TaskResult -> "taskEdit/${result.id.value}"
    }

// DEV-024: History's one route, split out the same way activitiesNavGraph/visionNavGraph/
// projectsNavGraph were (keeps StepwiseNavGraph itself from re-crossing detekt's LongMethod
// threshold). ROUTE_PROGRESS itself stays inline above, alongside the other tab routes.
private fun NavGraphBuilder.progressNavGraph(navController: NavHostController) {
    composable(
        route = ROUTE_HISTORY_FOR_SOURCE,
        arguments =
            listOf(
                navArgument(ARG_HISTORY_SOURCE_TYPE) { type = NavType.StringType },
                navArgument(ARG_HISTORY_SOURCE_ID) { type = NavType.StringType },
                navArgument(ARG_HISTORY_SOURCE_TITLE) {
                    type = NavType.StringType
                    nullable = true
                },
            ),
    ) {
        HistoryRoute(onBack = { navController.popBackStack() })
    }
}

// DEV-023: Project management routes, split out the same way activitiesNavGraph/visionNavGraph
// were (keeps StepwiseNavGraph itself from re-crossing detekt's LongMethod threshold).
private fun NavGraphBuilder.projectsNavGraph(navController: NavHostController) {
    composable(ROUTE_PROJECTS) {
        ProjectListRoute(
            onProjectClick = { projectId -> navController.navigate("projectEdit/${projectId.value}") },
            onAddProjectClick = { navController.navigate(ROUTE_PROJECT_CREATE) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(ROUTE_PROJECT_CREATE) {
        ProjectFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_PROJECT_EDIT,
        arguments = listOf(navArgument(ARG_PROJECT_ID) { type = NavType.StringType }),
    ) {
        ProjectFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
}

// Split out of StepwiseNavGraph the same way activitiesNavGraph was (detekt LongMethod).
private fun NavGraphBuilder.visionNavGraph(navController: NavHostController) {
    composable(ROUTE_LIFE_PLAN) {
        LifePlanRoute(
            onEditWholeLifeVision = { navController.navigate(ROUTE_VISION_WHOLE_LIFE) },
            onEditAreaVision = { lifeAreaId -> navController.navigate("visionArea/${lifeAreaId.value}") },
            onManageLifeAreas = { navController.navigate(ROUTE_LIFE_AREAS) },
        )
    }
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
        VisionFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_VISION_AREA,
        arguments = listOf(navArgument(ARG_LIFE_AREA_ID) { type = NavType.StringType }),
    ) {
        VisionFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
}

// Split out of StepwiseNavGraph (detekt LongMethod, DEV-018: eight new routes pushed it over
// the 60-line threshold) - purely a graph-registration extraction, not a behavior change.
private fun NavGraphBuilder.activitiesNavGraph(navController: NavHostController) {
    composable(ROUTE_ACTIVITIES) {
        ActivitiesRoute(
            onActivityClick = { activityId -> navController.navigate("activityDetail/${activityId.value}") },
            onAddActivityClick = { navController.navigate(ROUTE_ACTIVITY_CREATE) },
        )
    }
    composable(ROUTE_ACTIVITY_CREATE) {
        ActivityFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_ACTIVITY_EDIT,
        arguments = listOf(navArgument(ARG_ACTIVITY_ID) { type = NavType.StringType }),
    ) {
        ActivityFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_ACTIVITY_DETAIL,
        arguments = listOf(navArgument(ARG_ACTIVITY_ID) { type = NavType.StringType }),
    ) { backStackEntry ->
        val activityId = backStackEntry.arguments?.getString(ARG_ACTIVITY_ID)
        ActivityDetailRoute(
            onBack = { navController.popBackStack() },
            onEditClicked = { navController.navigate("activityEdit/$activityId") },
        )
    }
    composable(ROUTE_HABITS) {
        HabitsRoute(
            onHabitClick = { habitId -> navController.navigate("habitDetail/${habitId.value}") },
            onAddHabitClick = { navController.navigate(ROUTE_HABIT_CREATE) },
        )
    }
    composable(ROUTE_HABIT_CREATE) {
        HabitFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_HABIT_EDIT,
        arguments = listOf(navArgument(ARG_HABIT_ID) { type = NavType.StringType }),
    ) {
        HabitFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_HABIT_DETAIL,
        arguments = listOf(navArgument(ARG_HABIT_ID) { type = NavType.StringType }),
    ) { backStackEntry ->
        val habitId = backStackEntry.arguments?.getString(ARG_HABIT_ID)
        HabitDetailRoute(
            onBack = { navController.popBackStack() },
            onEditClicked = { navController.navigate("habitEdit/$habitId") },
        )
    }
}

// DEV-024 user-flow review (HIGH): saveState/restoreState keep each tab's own backstack entry -
// and ViewModel - alive across a tab switch, the same way Compose Navigation's own bottom-nav
// recipe works. Without them Progress's category/period selection reset to defaults every time a
// user tapped away and back, the first tab where a per-tab UI selection made that loss visible.
private fun NavController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(ROUTE_TODAY) {
            inclusive = false
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
