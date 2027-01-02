package com.stepwise.app

import androidx.compose.ui.test.onAllNodesWithText
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimerSpec
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** What is left after a short timer: a strip for a few seconds and its time in the statistics. */
class EndedTest : Screens() {
    private val plank =
        Item("plank", "Планка", Sample.today, schedule = Schedule(Sample.today), timer = TimerSpec.Down(40))

    private fun runIt(route: Route): AppModel {
        val model = open(route, listOf(plank))
        val today = Moment(checkNotNull(model.data.value), now, Sample.zone)
        val root =
            today.planner
                .plan(Sample.today)
                .lines
                .single()
        model.actions.startTimer(refOf(root, root, Sample.today))
        runBlocking { model.settled() }
        now += 40.seconds
        runBlocking { model.beat() }
        return model
    }

    @Test
    fun stripGoesAwayByItself() {
        val model = runIt(Route.Today)
        assertNotNull(model.ended.value)
        screen.mainClock.advanceTimeBy(8000)
        screen.waitForIdle()
        assertNull(model.ended.value)
    }

    @Test
    fun statisticsTellSeconds() {
        runIt(Route.Statistics)
        screen.waitUntil(1000) { screen.onAllNodesWithText("40 сек").fetchSemanticsNodes().isNotEmpty() }
    }
}
