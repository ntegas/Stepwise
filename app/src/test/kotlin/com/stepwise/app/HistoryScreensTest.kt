package com.stepwise.app

import com.stepwise.app.ui.Route
import org.junit.Test

/** Histories of goals and deeds, and the statistics. */
class HistoryScreensTest : Screens() {
    @Test
    fun histories() {
        open(Route.History(itemId = "box"))
        shoot("History")
    }

    @Test
    fun moneyHistory() {
        open(Route.History(goalId = "save"))
        shoot("PathMoney")
    }

    @Test
    fun ownUnitHistory() {
        open(Route.History(goalId = "run300"))
        shoot("PathOwn")
    }

    @Test
    fun stagesHistory() {
        open(Route.History(goalId = "job"))
        shoot("PathStages")
    }

    @Test
    fun statistics() {
        open(Route.Statistics)
        shoot("Stats")
        tap("30 дней")
        shoot("Stats30")
        tap("Год")
        shoot("StatsYear")
    }

    @Test
    fun noStatistics() {
        open(Route.Statistics, records = emptyList())
        shoot("StatsEmpty")
    }
}
