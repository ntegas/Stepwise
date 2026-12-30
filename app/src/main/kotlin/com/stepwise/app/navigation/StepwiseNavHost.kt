package com.stepwise.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.stepwise.app.LocalDefaultsSeederViewModel
import com.stepwise.app.R
import com.stepwise.app.calendar.CalendarConflictNotice
import com.stepwise.app.calendar.TaskCalendarRoute
import com.stepwise.app.isLocalOnlyBuild
import com.stepwise.core.designsystem.component.StepwiseFloatingTabBar
import com.stepwise.core.designsystem.component.StepwiseNavigationItem
import com.stepwise.core.designsystem.component.StepwiseTabIcons
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.TaskId
import com.stepwise.feature.activities.ARG_TRACK_ROUTINE_TIME
import com.stepwise.feature.activities.ActivitiesRoute
import com.stepwise.feature.activities.ActivityDetailRoute
import com.stepwise.feature.activities.ActivityFormRoute
import com.stepwise.feature.activities.HabitDetailRoute
import com.stepwise.feature.activities.HabitFormRoute
import com.stepwise.feature.activities.HabitsRoute
import com.stepwise.feature.goals.ArchiveRoute
import com.stepwise.feature.goals.GoalDetailRoute
import com.stepwise.feature.goals.GoalFormRoute
import com.stepwise.feature.goals.GoalsRoute
import com.stepwise.feature.goals.LifeAreaGoalsRoute
import com.stepwise.feature.goals.ProjectFormRoute
import com.stepwise.feature.goals.ProjectListRoute
import com.stepwise.feature.onboardingauth.SignInRoute
import com.stepwise.feature.progress.HistoryRoute
import com.stepwise.feature.progress.PersonalHistoryRoute
import com.stepwise.feature.progress.ProgressRoute
import com.stepwise.feature.progress.WeeklyReviewRoute
import com.stepwise.feature.settings.SettingsRoute
import com.stepwise.feature.vision.LifePlanRoute

private const val ROUTE_SIGN_IN = "signIn"
internal const val ROUTE_TODAY = "today"
private const val ROUTE_GOALS = "goals"
internal const val ROUTE_PLAN = "plan"
internal const val ROUTE_NEXT_WEEK = "planNextWeek"
internal const val ROUTE_WEEK_REVIEW = "weeklyReview"
internal const val ROUTE_GOAL_CREATE = "goalCreate" // internal: TasksSearchNavGraph.kt's routeForQuickAddType too
internal const val ARG_GOAL_ID = "goalId"
private const val ROUTE_GOAL_DETAIL = "goalDetail/{$ARG_GOAL_ID}"
private const val ROUTE_GOAL_EDIT = "goalEdit/{$ARG_GOAL_ID}"

// DEV-018: reached from the Goals tab, not tabs themselves - see GoalsListScreen's own
// "Manage" row KDoc for why Activities/Habits have no bottom-nav tab of their own.
private const val ROUTE_ACTIVITIES = "activities"
private const val ARG_ACTIVITY_ID = "activityId"
private const val ROUTE_ACTIVITY_DETAIL =
    "activityDetail/{$ARG_ACTIVITY_ID}?$EDIT_SESSION={$EDIT_SESSION}&$ARG_TRACK_ROUTINE_TIME={$ARG_TRACK_ROUTINE_TIME}"
private const val ROUTE_ACTIVITY_EDIT = "activityEdit/{$ARG_ACTIVITY_ID}"
private const val ROUTE_HABITS = "habits"
private const val ARG_HABIT_ID = "habitId"
private const val ROUTE_HABIT_DETAIL = "habitDetail/{$ARG_HABIT_ID}?$EDIT_SESSION={$EDIT_SESSION}"
private const val ROUTE_HABIT_EDIT = "habitEdit/{$ARG_HABIT_ID}"

// DEV-021: reached from the Goals tab's own ManageRow, not a tab itself - same reasoning as
// Activities/Habits above (/PRODUCT_CANON.md's "no separate main tab per internal entity", and
// the Life Plan's own "reviewed occasionally, not daily" framing).
private const val ROUTE_LIFE_PLAN = "lifePlan"
internal const val ROUTE_LIFE_AREAS = "lifeAreas"
internal const val ROUTE_LIFE_AREA_CREATE = "lifeAreaCreate"
internal const val ARG_LIFE_AREA_ID = "lifeAreaId"
internal const val ROUTE_LIFE_AREA_EDIT = "lifeAreaEdit/{$ARG_LIFE_AREA_ID}"
internal const val ROUTE_LIFE_AREA_GOALS = "lifeAreaGoals/{$ARG_LIFE_AREA_ID}"
internal const val ROUTE_VISION_WHOLE_LIFE = "visionWholeLife"
internal const val ROUTE_VISION_AREA = "visionArea/{$ARG_LIFE_AREA_ID}"

// DEV-023: reached from the Goals tab's own ManageRow, not a tab itself - same reasoning as
// Activities/Habits/Life Plan above.
private const val ROUTE_PROJECTS = "projects"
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
// Activities/Habits/Life Plan/Projects above. internal, not private: TasksSearchNavGraph.kt
// (split out below once this file crossed detekt's per-file TooManyFunctions threshold) needs
// these too.
internal const val ROUTE_INBOX = "inbox"
internal const val ROUTE_SEARCH = "search"
internal const val ROUTE_TASK_CREATE = "taskCreate"
internal const val ARG_TASK_ID = "taskId"
internal const val ROUTE_TASK_EDIT = "taskEdit/{$ARG_TASK_ID}"

// DEV-030: reached from the Today tab's own Settings icon (ADR-021) - not a tab itself, same
// reasoning as every other drill-down destination above.
private const val ROUTE_ARCHIVE = "archive"

// ERR-006's library critique: a separate route (not a ROUTE_ARCHIVE nav arg, which would need a
// defaultValue shared by both callers) so the Activities library's "Open archive" button can ask
// ArchiveRoute to call out an empty Activities group explicitly, while Settings' own entry point
// keeps behaving exactly as before.
internal const val ROUTE_ARCHIVE_ACTIVITIES = "archive/activity"
internal const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PHONE_CALENDAR = "phoneCalendar"
private const val ROUTE_PERSONAL_HISTORY = "personalHistory"

private val TAB_ROUTES = setOf(ROUTE_TODAY, ROUTE_GOALS, ROUTE_PLAN, ROUTE_PROGRESS)

// Every list/hub screen the design's own mockups (`docs/design/ui`) render with a
// `dc-import name="TabBar"` - confirmed file by file, not guessed: Today/Goals/Plan/Progress
// (TAB_ROUTES itself) plus Activities/Habits/Inbox/LifeArea/LifePlan/Projects/PersonalHistory.
// Only a true single-entity screen (Goal/Activity/Habit Detail/Create/Edit, Search, Settings,
// Timer, Vision, Auth, QuickAdd, WeeklyReview) omits it there and so is left out here too.
// Before this set existed, every one of those hub screens hid the bar entirely below
// TAB_ROUTES - the owner's reported "can't get back to Today after opening a Life Area" bug:
// the only way back was that screen's own top-bar arrow, which returns to wherever it was
// reached *from* (Goals or Progress), never directly to Today.
private val BOTTOM_BAR_VISIBLE_ROUTES =
    TAB_ROUTES +
        setOf(
            ROUTE_ACTIVITIES,
            ROUTE_HABITS,
            ROUTE_INBOX,
            ROUTE_LIFE_AREA_GOALS,
            ROUTE_LIFE_PLAN,
            ROUTE_PROJECTS,
            ROUTE_PERSONAL_HISTORY,
            ROUTE_ACTION_LISTS,
            ROUTE_PROGRAMMES,
            ROUTE_ROUTINES,
            ROUTE_HISTORY_FOR_SOURCE,
            ROUTE_COMPOSITION_HISTORY,
            ROUTE_ROUTINE_DEEP_LINK,
        )

/**
 * `/ROADMAP.md` DEV-017 grows this graph from DEV-016's Today/Goals shape into Today/Goals/Plan
 * as sibling tabs under one [StepwiseFloatingTabBar]; DEV-024 completes the set with Progress,
 * the 4th tab `/PRODUCT_CANON.md` §70 names. The bar itself only ever shows these 4
 * (`/PRODUCT_CANON.md`'s "no separate main tab per internal entity"), but it stays visible and
 * usable on every list/hub screen [BOTTOM_BAR_VISIBLE_ROUTES] names - only a true single-entity
 * screen (Goal/Activity/Habit Detail/Create/Edit, Search, Settings, Timer, Vision, ...) hides it,
 * matching each mockup's own `dc-import name="TabBar"` presence under `docs/design/ui`.
 * [SessionViewModel] remains the single source of truth for Sign In vs. authenticated.
 *
 * FB-D03 (owner-approved redesign, 2026-12-11, `DESIGN_HANDOFF.md` §7.1/§7.3): the global "+"
 * now renders on every tab, including Goals — previously excluded via a `QUICK_ADD_FAB_ROUTES`
 * set because `GoalsRoute` rendered its own competing "Add Goal" FAB in the same corner (DEV-025
 * CRITICAL finding). That FAB moved into `GoalsRoute`'s own top-bar action instead (see
 * `GoalsListScreen.kt`), so there is exactly one "+" affordance on Goals again, not two.
 */
@Composable
internal fun StepwiseNavHost(
    sessionViewModel: SessionViewModel = hiltViewModel(),
    calendarConflicts: Set<TaskId> = emptySet(),
    deepLinkRoutine: RoutineDeepLink? = null,
) {
    val navController = rememberNavController()
    hiltViewModel<LocalDefaultsSeederViewModel>()
    if (!isLocalOnlyBuild) {
        val userId by sessionViewModel.userId.collectAsStateWithLifecycle()
        // Plan §3's own widget deep link: one combined effect, not two independent ones, so the
        // reset-to-Today/Sign-In navigation below always finishes before the deep link's own
        // navigate() call - two separately launched LaunchedEffects give no such ordering
        // guarantee even when keyed on the same values.
        var handledDeepLink by rememberSaveable { mutableStateOf<String?>(null) }
        LaunchedEffect(userId, deepLinkRoutine) {
            val destination = if (userId != null) ROUTE_TODAY else ROUTE_SIGN_IN
            navController.navigate(destination) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
            val deepLinkKey = deepLinkRoutine?.let { "${it.compositionId}|${it.date}" }
            if (userId != null && deepLinkRoutine != null && deepLinkKey != handledDeepLink) {
                handledDeepLink = deepLinkKey
                navController.navigate(routineDeepLinkRoute(deepLinkRoutine.compositionId, deepLinkRoutine.date))
            }
        }
    }

    val currentRoute =
        navController
            .currentBackStackEntryAsState()
            .value
            ?.destination
            ?.route
            ?.let { if (it == ROUTE_NEXT_WEEK || it == ACTION_LISTS_DESTINATION) ROUTE_PLAN else it }

    var showQuickAdd by remember { mutableStateOf(false) }

    Scaffold(
        bottomBar = {
            if (currentRoute in BOTTOM_BAR_VISIBLE_ROUTES) {
                StepwiseTabBar(
                    navController = navController,
                    currentRoute = currentRoute,
                    onQuickAddClick = { showQuickAdd = true },
                )
            }
        },
    ) { padding ->
        StepwiseNavGraph(
            navController = navController,
            modifier =
                if (currentRoute in
                    BOTTOM_BAR_VISIBLE_ROUTES
                ) {
                    Modifier.padding(padding).consumeWindowInsets(padding)
                } else {
                    Modifier
                },
        )
    }

    if (showQuickAdd) {
        ActionMenu(navController) { showQuickAdd = false }
    }
    CalendarConflictNotice(calendarConflicts, currentRoute in BOTTOM_BAR_VISIBLE_ROUTES && !showQuickAdd) {
        navController.navigate(ROUTE_PHONE_CALENDAR)
    }
}

@Composable
private fun StepwiseTabBar(
    navController: NavController,
    currentRoute: String?,
    onQuickAddClick: () -> Unit,
) {
    StepwiseFloatingTabBar(
        items =
            listOf(
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_today),
                    icon = StepwiseTabIcons.today,
                    iconContentDescription = stringResource(R.string.nav_tab_today_content_description),
                    selected = currentRoute == ROUTE_TODAY,
                    onClick = { navController.navigateToTab(ROUTE_TODAY) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_goals),
                    icon = StepwiseTabIcons.goals,
                    iconContentDescription = stringResource(R.string.nav_tab_goals_content_description),
                    selected = currentRoute == ROUTE_GOALS,
                    onClick = { navController.navigateToTab(ROUTE_GOALS) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_plan),
                    icon = StepwiseTabIcons.tasks,
                    iconContentDescription = stringResource(R.string.nav_tab_plan_content_description),
                    selected = currentRoute == ROUTE_PLAN,
                    onClick = { navController.navigateToTab(ROUTE_ACTION_LISTS, restore = false) },
                ),
                StepwiseNavigationItem(
                    label = stringResource(R.string.nav_tab_progress),
                    icon = StepwiseTabIcons.progress,
                    iconContentDescription = stringResource(R.string.nav_tab_progress_content_description),
                    selected = currentRoute == ROUTE_PROGRESS,
                    onClick = { navController.navigateToTab(ROUTE_PROGRESS) },
                ),
            ),
        quickAdd =
            StepwiseTopBarAction(
                icon = StepwiseTabIcons.add,
                contentDescription = stringResource(R.string.quick_add_content_description),
                onClick = onQuickAddClick,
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
        startDestination = if (isLocalOnlyBuild) ROUTE_TODAY else ROUTE_SIGN_IN,
        modifier = modifier,
    ) {
        composable(ROUTE_SIGN_IN) { SignInRoute() }
        settingsNavGraph(navController)
        goalsNavGraph(navController)
        composable(ROUTE_PROGRESS) {
            ProgressRoute(
                onPersonalHistory = { navController.navigate(ROUTE_PERSONAL_HISTORY) },
                onSearchClick = { navController.navigate(ROUTE_SEARCH) },
                onLifeAreaClick = { navController.navigate("lifeAreaGoals/${Uri.encode(it.value)}") },
                onWeeklyReview = { navController.navigate(ROUTE_WEEK_REVIEW) },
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
        // Defined in TasksSearchNavGraph.kt, not this file - DEV-025's own additions pushed this
        // file's top-level function count past detekt's per-file TooManyFunctions threshold.
        tasksInboxNavGraph(navController)
        routineNavGraph(navController)
        programmeNavGraph(navController)
        searchNavGraph(navController)
    }
}

private fun NavGraphBuilder.settingsNavGraph(navController: NavHostController) {
    val back: () -> Unit = { navController.popBackStack() }
    composable(ROUTE_SETTINGS) {
        SettingsRoute(
            onBack = back,
            onVisionClick = { navController.navigate(ROUTE_VISION_WHOLE_LIFE) },
            onLifeAreasClick = { navController.navigate(ROUTE_LIFE_PLAN) },
            onArchiveClick = { navController.navigate(ROUTE_ARCHIVE) },
            showCloudSettings = !isLocalOnlyBuild,
            onPhoneCalendarClick = { navController.navigate(ROUTE_PHONE_CALENDAR) },
        )
    }
    composable(ROUTE_ARCHIVE) {
        ArchiveRoute(
            onBack = back,
            onOpen = { kind, id -> navController.navigate(archiveDestination(kind, id)) },
        )
    }
    composable(ROUTE_PHONE_CALENDAR) {
        TaskCalendarRoute(onBack = back, onOpenTask = { navController.navigate(taskEditRoute(it)) })
    }
}

private fun NavGraphBuilder.goalsNavGraph(navController: NavHostController) {
    composable(ROUTE_GOALS) {
        GoalsRoute(
            onGoalClick = { goalId -> navController.navigate("goalDetail/${goalId.value}") },
            onLifeAreaClick = { navController.navigate("lifeAreaGoals/${Uri.encode(it.value)}") },
            onAddLifeArea = { navController.navigate(ROUTE_LIFE_AREA_CREATE) },
            onActivitiesClick = { navController.navigate(ROUTE_ACTIVITIES) },
            onHabitsClick = { navController.navigate(ROUTE_HABITS) },
            onLifePlanClick = { navController.navigate(ROUTE_LIFE_PLAN) },
            onProjectsClick = { navController.navigate(ROUTE_PROJECTS) },
            onProgrammesClick = { navController.navigate(ROUTE_PROGRAMMES) },
            onRoutinesClick = { navController.navigate(ROUTE_ROUTINES) },
            onInboxClick = { navController.navigate(ROUTE_INBOX) },
            onSearchClick = { navController.navigate(ROUTE_SEARCH) },
        )
    }
    composable(
        route = "$ROUTE_GOAL_CREATE?$ARG_LIFE_AREA_ID={$ARG_LIFE_AREA_ID}",
        arguments =
            listOf(
                navArgument(ARG_LIFE_AREA_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) {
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
            links = navController.goalLinks(),
            onEditClick = { goalId: GoalId -> navController.navigate("goalEdit/${goalId.value}") },
            onBack = { navController.popBackStack() },
        )
    }
}

// DEV-024: History's one route, split out the same way activitiesNavGraph/visionNavGraph/
// projectsNavGraph were (keeps StepwiseNavGraph itself from re-crossing detekt's LongMethod
// threshold). ROUTE_PROGRESS itself stays inline above, alongside the other tab routes.
private fun NavGraphBuilder.progressNavGraph(navController: NavHostController) {
    composable(ROUTE_PERSONAL_HISTORY) {
        PersonalHistoryRoute(
            onBack = { navController.popBackStack() },
            onOpenActivity = { navController.navigate("activityDetail/${Uri.encode(it)}") },
        )
    }
    composable(ROUTE_WEEK_REVIEW) {
        WeeklyReviewRoute(
            onBack = { navController.popBackStack() },
            onNextWeek = { navController.navigate(ROUTE_NEXT_WEEK) },
            onAddAction = { navController.navigate("$ROUTE_TASK_CREATE?$ARG_GOAL_ID=${Uri.encode(it.value)}") },
            onEditGoal = { navController.navigate("goalEdit/${Uri.encode(it.value)}") },
        )
    }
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
        HistoryRoute(onBack = { navController.popBackStack() }, onEdit = { navController.editFromHistory(it) })
    }
}

// DEV-023: Project management routes, split out the same way activitiesNavGraph/visionNavGraph
// were (keeps StepwiseNavGraph itself from re-crossing detekt's LongMethod threshold).
private fun NavGraphBuilder.projectsNavGraph(navController: NavHostController) {
    composable(ROUTE_PROJECTS) {
        ProjectListRoute(
            onProjectClick = { projectId -> navController.navigate("projectEdit/${projectId.value}") },
            onAddProjectClick = { navController.navigate(actionRoute(ActionOption.LIST)) },
            onBack = { navController.popBackStack() },
        )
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
    composable(
        route = ROUTE_LIFE_AREA_GOALS,
        arguments = listOf(navArgument(ARG_LIFE_AREA_ID) { type = NavType.StringType }),
    ) {
        LifeAreaGoalsRoute(
            onEditAreaVision = { navController.navigate("visionArea/${Uri.encode(it.value)}") },
            onBack = { navController.popBackStack() },
            onGoalClick = { navController.navigate("goalDetail/${Uri.encode(it.value)}") },
            onAddGoal = { navController.navigate("$ROUTE_GOAL_CREATE?$ARG_LIFE_AREA_ID=${Uri.encode(it.value)}") },
            onActionClick = { action ->
                val route =
                    when (action.kind) {
                        ExecutableKind.TASK -> taskEditRoute(action.id)
                        ExecutableKind.ACTIVITY -> "activityDetail/${Uri.encode(action.id)}"
                        ExecutableKind.HABIT -> "habitDetail/${Uri.encode(action.id)}"
                    }
                navController.navigate(route)
            },
            onAddAction = { navController.navigate("$ROUTE_TASK_CREATE?$ARG_GOAL_ID=${Uri.encode(it.value)}") },
        )
    }
    composable(ROUTE_LIFE_PLAN) {
        LifePlanRoute(
            onBack = { navController.popBackStack() },
            onGoals = { navController.navigate(ROUTE_GOALS) },
            onSearch = { navController.navigate(ROUTE_SEARCH) },
            onOpenArea = { navController.navigate("lifeAreaGoals/${Uri.encode(it.value)}") },
            onEditWholeLifeVision = { navController.navigate(ROUTE_VISION_WHOLE_LIFE) },
            onEditAreaVision = { lifeAreaId -> navController.navigate("visionArea/${lifeAreaId.value}") },
            onManageLifeAreas = { navController.navigate(ROUTE_LIFE_AREAS) },
        )
    }
    areaEditors(navController)
}

// Split out of StepwiseNavGraph (detekt LongMethod, DEV-018: eight new routes pushed it over
// the 60-line threshold) - purely a graph-registration extraction, not a behavior change.
private fun NavGraphBuilder.activitiesNavGraph(navController: NavHostController) {
    composable(ROUTE_ACTIVITIES) {
        ActivitiesRoute(
            onBack = { navController.popBackStack() },
            onActivityClick = { activityId -> navController.navigate("activityDetail/${activityId.value}") },
            onAddActivityClick = { navController.navigate(actionRoute(ActionOption.TIMER)) },
            onArchiveClick = { navController.navigate(ROUTE_ARCHIVE_ACTIVITIES) },
            onSearchClick = { navController.navigate(ROUTE_SEARCH_ACTIVITIES) },
        )
    }
    activitiesArchiveDestination(navController)
    composable(
        route = ROUTE_ACTIVITY_EDIT,
        arguments = listOf(navArgument(ARG_ACTIVITY_ID) { type = NavType.StringType }),
    ) {
        ActivityFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_ACTIVITY_DETAIL,
        arguments =
            detailArguments(ARG_ACTIVITY_ID) +
                navArgument(ARG_TRACK_ROUTINE_TIME) {
                    type = NavType.BoolType
                    defaultValue = false
                },
    ) { backStackEntry ->
        val activityId = backStackEntry.arguments?.getString(ARG_ACTIVITY_ID)
        ActivityDetailRoute(
            onBack = { navController.popBackStack() },
            onEditClicked = { navController.navigate("activityEdit/$activityId") },
            onGoalClicked = { goalId -> navController.navigate("goalDetail/${goalId.value}") },
        )
    }
    composable(ROUTE_HABITS) {
        HabitsRoute(
            onBack = { navController.popBackStack() },
            onHabitClick = { habitId -> navController.navigate("habitDetail/${habitId.value}") },
            onAddHabitClick = { navController.navigate(actionRoute(ActionOption.REGULARITY)) },
        )
    }
    composable(
        route = ROUTE_HABIT_EDIT,
        arguments = listOf(navArgument(ARG_HABIT_ID) { type = NavType.StringType }),
    ) {
        HabitFormRoute(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
    }
    composable(
        route = ROUTE_HABIT_DETAIL,
        arguments = detailArguments(ARG_HABIT_ID),
    ) { backStackEntry ->
        val habitId = backStackEntry.arguments?.getString(ARG_HABIT_ID)
        HabitDetailRoute(
            onBack = { navController.popBackStack() },
            onEditClicked = { navController.navigate("habitEdit/$habitId") },
            onGoalClicked = { goalId -> navController.navigate("goalDetail/${goalId.value}") },
        )
    }
}

// DEV-024 user-flow review (HIGH): saveState/restoreState keep each tab's own backstack entry -
// and ViewModel - alive across a tab switch, the same way Compose Navigation's own bottom-nav
// recipe works. Without them Progress's category/period selection reset to defaults every time a
// user tapped away and back, the first tab where a per-tab UI selection made that loss visible.
private fun NavController.navigateToTab(
    route: String,
    restore: Boolean = route != ROUTE_TODAY,
) {
    navigate(route) {
        popUpTo(ROUTE_TODAY) {
            inclusive = false
            saveState = true
        }
        launchSingleTop = true
        // Today is the pop target, so restoring it can reopen the hub just popped above it.
        restoreState = restore
    }
}
