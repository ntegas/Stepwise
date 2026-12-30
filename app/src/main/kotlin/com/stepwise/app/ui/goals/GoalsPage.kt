package com.stepwise.app.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Bar
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Segments
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.icon
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.lists.AnyRow
import com.stepwise.app.ui.lists.TabHead
import com.stepwise.app.ui.lists.topDeeds
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.GoalProgress
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Metric

private const val AREAS_IN_ROW = 2

/** Goals that are not deleted, in the order they were created. */
@Composable
private fun rememberGoals(withArchived: Boolean = false): List<GoalProgress> {
    val scene = scene
    return remember(scene) {
        val progress = Progress(scene.data)
        scene.data.goals.values
            .filter { it.deletedOn == null && (withArchived || it.archivedOn == null) }
            .sortedBy { it.position }
            .map(progress::of)
    }
}

@Composable
fun GoalsPage() {
    val scene = scene
    val goals = rememberGoals()
    val (reached, open) = goals.partition { it.reachedOn != null }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Page {
        TabHead(scene.text(R.string.tab_goals)) {
            IconButton(Icon.Search, scene.text(R.string.search)) { scene.go.to(Route.Search) }
            IconButton(Icon.Plus, scene.text(R.string.new_goal)) { scene.go.to(Route.Create(2)) }
        }
        Segments(listOf(scene.text(R.string.areas_tab), scene.text(R.string.goals_all)), tab) { tab = it }
        Column(Modifier.padding(top = 14.dp)) {
            when {
                tab == 0 -> Areas(open)
                goals.isEmpty() ->
                    Empty(
                        Icon.Goal,
                        scene.text(R.string.goals_empty),
                        scene.text(R.string.goals_empty_text),
                        top = 56,
                    ) {
                        Button(
                            scene.text(R.string.goal_create),
                            Modifier.width(260.dp),
                        ) { scene.go.to(Route.Create(2)) }
                    }
                open.isNotEmpty() -> GoalRows(open)
            }
            if (tab == 1 && reached.isNotEmpty()) {
                Button(
                    scene.text(R.string.goals_reached_row, reached.size),
                    Modifier.fillMaxWidth(),
                    ButtonKind.GHOST,
                ) { scene.go.to(Route.GoalsReached) }
            }
        }
    }
}

@Composable
private fun Areas(goals: List<GoalProgress>) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val scene = scene
        Area.entries.chunked(AREAS_IN_ROW).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { area ->
                    AreaTile(area, goals.count { it.goal.area == area }, Modifier.weight(1f)) {
                        scene.go.to(Route.AreaPage(area.name))
                    }
                }
            }
        }
    }

@Composable
private fun AreaTile(
    area: Area,
    count: Int,
    modifier: Modifier,
    onOpen: () -> Unit,
) = Column(
    modifier
        .heightIn(min = 118.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(colors.card)
        .tap(onTap = onOpen)
        .padding(14.dp),
    Arrangement.SpaceBetween,
) {
    val scene = scene
    Icon(area.icon, size = 28.dp, color = colors.of(area))
    Column(Modifier.padding(top = 12.dp)) {
        Txt(scene.words.area(area), weight = W600, line = 1.2f)
        val goals = if (count == 0) scene.text(R.string.goals_none) else scene.words.count(R.plurals.goals_count, count)
        Note(goals, Modifier.padding(top = 3.dp))
    }
}

@Composable
fun GoalRows(goals: List<GoalProgress>) = Card { goals.forEachIndexed { at, progress -> GoalRow(progress, at == 0) } }

@Composable
private fun GoalRow(
    progress: GoalProgress,
    isFirst: Boolean,
) = Column {
    val scene = scene
    val goal = progress.goal
    if (!isFirst) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .tap { scene.go.to(Route.GoalPage(goal.id)) }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        val area = goal.area
        Icon(area?.icon ?: Icon.Goal, size = 24.dp, color = area?.let { colors.of(it) } ?: colors.second)
        Column(Modifier.weight(1f)) {
            Txt(goal.title, size = 17, weight = W500, line = 1.3f)
            Note(stateOf(scene, progress), Modifier.padding(top = 2.dp))
            if (progress.target !=
                null
            ) {
                Bar(if (progress.reachedOn == null) progress.share else 1.0, Modifier.padding(top = 8.dp))
            }
        }
        Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

/** "72 из 100 ч · до 31 марта" */
fun stateOf(
    scene: Scene,
    progress: GoalProgress,
): String {
    val goal = progress.goal
    val today = scene.moment.today
    progress.reachedOn?.let { return scene.text(R.string.reached_on_row, scene.words.date(it, today)) }
    val target = progress.target
    val count =
        when {
            goal.metric == Metric.NONE -> scene.text(R.string.not_reached)
            target == null -> scene.words.long(goal.measure, progress.value)
            else -> scene.words.ofTarget(goal, progress.value, target)
        }
    val until = goal.deadline?.let { scene.text(R.string.goal_until, scene.words.date(it, today)) }
    val paused = scene.text(R.string.on_pause).takeIf { goal.pausedOn != null }
    return listOfNotNull(count, until, paused).joinToString(" · ")
}

@Composable
fun GoalsReachedPage() =
    Page {
        val scene = scene
        val reached =
            rememberGoals(
                withArchived = true,
            ).filter { it.reachedOn != null }.sortedByDescending { it.reachedOn }
        Head(scene.text(R.string.goals_reached_title), { scene.go.back() }, scene.text(R.string.back))
        if (reached.isNotEmpty()) GoalRows(reached)
    }

/** One sphere: its goals and the deeds that belong to it. */
@Composable
fun AreaPage(route: Route.AreaPage) {
    val scene = scene
    val area = Area.valueOf(route.area)
    val goals = rememberGoals().filter { it.goal.area == area && it.reachedOn == null }
    val rows = rememberRows(isFolded = true)
    val plan = remember(scene) { scene.moment.planner.plan(scene.moment.today) }
    val lines =
        (plan.overdue + plan.lines + plan.soon).filter { line ->
            areaOf(scene, line.item) == area || line.owner?.let { areaOf(scene, it) } == area
        }
    val shown = lines.map { it.item.id }.toSet()
    val loose =
        remember(scene) { topDeeds(scene).filter { it.goalId == null && it.area == area } }.filter {
            it.id !in
                shown
        }
    val create = { scene.go.to(Route.Create(2, area = area.name)) }
    Page {
        Head("", { scene.go.back() }, scene.text(R.string.back))
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Icon(area.icon, size = 34.dp, color = colors.of(area))
            Title(scene.words.area(area))
        }
        if (goals.isEmpty()) {
            val wish = scene.words.array(R.array.area_wishes)[area.ordinal]
            Empty(area.icon, scene.text(R.string.area_empty), scene.text(R.string.area_empty_text, wish), top = 24) {
                Button(scene.text(R.string.goal_create), Modifier.width(260.dp)) { create() }
            }
        } else {
            GoalRows(goals)
        }
        if (lines.isNotEmpty()) {
            Section(scene.text(R.string.area_today))
            Card { lines.forEachIndexed { at, line -> DeedRow(line, line, plan.day, rows, at == 0) } }
        }
        if (loose.isNotEmpty()) {
            Section(scene.text(R.string.area_loose))
            Card { loose.forEachIndexed { at, item -> AnyRow(item, at == 0, rows) } }
        }
        if (goals.isNotEmpty()) {
            Button(
                scene.text(R.string.area_new_goal),
                Modifier.fillMaxWidth().padding(top = 14.dp),
                ButtonKind.SOFT,
                Icon.Plus,
            ) { create() }
        }
    }
}

private fun areaOf(
    scene: Scene,
    item: Item,
): Area? = item.goalId?.let(scene.data.goals::get)?.area ?: item.area
