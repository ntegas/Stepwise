package com.stepwise.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.toRoute
import com.stepwise.app.RowRef
import com.stepwise.app.phone.Door
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Repeat
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Pages of the app. A route holds only ids: the page reads everything else from the data. */
sealed interface Route {
    @Serializable data object Today : Route

    @Serializable data object Calendar : Route

    @Serializable data object Lists : Route

    @Serializable data object Goals : Route

    /** [kind]: 0 a deed, 1 a list, 2 a goal. */
    @Serializable
    data class Create(
        val kind: Int = 0,
        val listId: String? = null,
        val goalId: String? = null,
        val area: String? = null,
        val day: String? = null,
        val title: String = "",
    ) : Route

    /** [step] is a step to open at once, or [NEW] for a new one. */
    @Serializable
    data class Edit(
        val itemId: String,
        val row: String? = null,
        val step: String? = null,
    ) : Route

    /** Without a key the page finds the occurrence that is answered now. */
    @Serializable
    data class Deed(
        val itemId: String,
        val rootId: String? = null,
        val rootKey: String? = null,
        val key: String? = null,
        val day: String? = null,
        /** The row for typing the time is open at once. */
        val isTime: Boolean = false,
    ) : Route

    @Serializable
    data class ItemList(
        val listId: String,
        val tab: Int = 0,
    ) : Route

    /** "Зал": a deed whose steps take turns. */
    @Serializable
    data class Circle(
        val itemId: String,
        val tab: Int = 0,
    ) : Route

    /** "Грудь": one day of a circle with its own exercises. */
    @Serializable
    data class CircleDay(
        val itemId: String,
    ) : Route

    @Serializable data object Undated : Route

    @Serializable data object AllDeeds : Route

    @Serializable
    data class PickDeeds(
        val listId: String,
    ) : Route

    /** One occurrence from the history, to look at or to correct. */
    @Serializable
    data class Past(
        val itemId: String,
        val key: String,
        val day: String,
    ) : Route

    @Serializable
    data class GoalPage(
        val goalId: String,
    ) : Route

    @Serializable
    data class EditGoal(
        val goalId: String,
    ) : Route

    /** A new goal for a deed or a list that exists already. */
    @Serializable
    data class GoalFor(
        val itemId: String,
    ) : Route

    @Serializable
    data class AreaPage(
        val area: String,
    ) : Route

    @Serializable data object GoalsReached : Route

    /** The way of a goal, or of a deed when [itemId] is given. */
    @Serializable
    data class History(
        val goalId: String? = null,
        val itemId: String? = null,
    ) : Route

    @Serializable data object Statistics : Route

    @Serializable data object Search : Route

    @Serializable data object Settings : Route

    @Serializable data object Archive : Route

    @Serializable data object HowTo : Route

    @Serializable data object HowToMark : Route

    @Serializable
    data class Run(
        val rootId: String,
        val rootKey: String,
        val lineId: String,
        val day: String,
    ) : Route

    companion object {
        const val NEW = "new"

        /** The new deed starts without a date. */
        const val NO_DAY = "none"
    }
}

enum class Tab(
    val route: Route,
) {
    TODAY(Route.Today),
    CALENDAR(Route.Calendar),
    LISTS(Route.Lists),
    GOALS(Route.Goals),
}

/** Every way from one page to another. */
class Go(
    private val nav: NavController,
    private val onTab: (Tab) -> Unit,
) {
    fun back() {
        nav.popBackStack()
    }

    /** After [itemId] has been deleted its own page behind the form is left too. */
    fun backFrom(itemId: String) {
        back()
        val entry = nav.currentBackStackEntry ?: return
        val shown =
            when {
                entry.destination.hasRoute(Route.Deed::class) -> entry.toRoute<Route.Deed>().itemId
                entry.destination.hasRoute(Route.Circle::class) -> entry.toRoute<Route.Circle>().itemId
                entry.destination.hasRoute(Route.GoalPage::class) -> entry.toRoute<Route.GoalPage>().goalId
                entry.destination.hasRoute(Route.CircleDay::class) -> entry.toRoute<Route.CircleDay>().itemId
                else -> null
            }
        if (shown == itemId) back()
    }

    /** ＋ on the calendar creates for the day that is open there. */
    var createDay: String? = null

    /** The coming day that is open on the main page; null is today. */
    var shownDay by mutableStateOf<String?>(null)
        private set

    private var shownOn = ""

    /** The day that is open; the next morning it is today again. */
    fun dayShown(today: LocalDate): LocalDate =
        shownDay?.takeIf { shownOn == today.toString() }?.let(LocalDate::parse) ?: today

    fun turnTo(
        day: LocalDate,
        today: LocalDate,
    ) {
        shownOn = today.toString()
        shownDay = day.toString().takeIf { day != today }
    }

    /** The page of a day, from anywhere in the app. */
    fun day(
        day: LocalDate,
        today: LocalDate,
    ) {
        tab(Tab.TODAY)
        turnTo(day, today)
    }

    /** The row of Today whose calendar has to open, asked for by a notification. */
    var moving by mutableStateOf<String?>(null)

    /** Goes where a notification or the widget leads. What is not there any more leads to Today. */
    fun enter(
        door: Door,
        data: Data,
    ) {
        tab(Tab.TODAY)
        if (door is Door.Create) return to(Route.Create(day = door.day))
        val at = door.row ?: return
        val item = data.items[at.lineId.substringBefore('|')]?.takeIf { it.deletedOn == null } ?: return
        when {
            door is Door.Move -> moving = at.lineId
            door is Door.Run && data.runs[at.lineId]?.target == null -> run(at)
            door is Door.Open && door.isTime -> deed(item.id, at, isTime = true)
            else -> open(data, item, at)
        }
    }

    fun create() = to(Route.Create(day = createDay))

    fun to(route: Route) = nav.navigate(route) { launchSingleTop = true }

    fun tab(tab: Tab) {
        onTab(tab)
        if (tab == Tab.TODAY) shownDay = null
        // The second tap on a tab returns from any page inside it to its first one.
        if (nav.popBackStack(tab.route, inclusive = false)) return
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = false }
            launchSingleTop = true
        }
    }

    fun deed(
        itemId: String,
        at: RowRef? = null,
        isTime: Boolean = false,
    ) = to(Route.Deed(itemId, at?.rootId, at?.rootKey, at?.lineId, at?.day?.toString(), isTime))

    /** The page that fits the item: a list, a circle, one of its days, or an ordinary deed. */
    fun open(
        data: Data,
        item: Item,
        at: RowRef? = null,
    ) = when {
        item.isList -> to(Route.ItemList(item.id))
        item.schedule.repeat is Repeat.Circle -> to(Route.Circle(item.id))
        data.parent(item)?.schedule?.repeat is Repeat.Circle -> to(Route.CircleDay(item.id))
        else -> deed(item.id, at)
    }

    /** The history that fits the item: a list and a circle keep it on their own page. */
    fun history(item: Item) =
        when {
            item.isList -> to(Route.ItemList(item.id, tab = 1))
            item.schedule.repeat is Repeat.Circle -> to(Route.Circle(item.id, tab = 2))
            else -> to(Route.History(itemId = item.id))
        }

    fun run(at: RowRef) = to(Route.Run(at.rootId, at.rootKey, at.lineId, at.day.toString()))
}
