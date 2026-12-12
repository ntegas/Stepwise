package com.stepwise.feature.plan

import com.stepwise.core.common.endOfMonth
import com.stepwise.core.common.endOfYear
import com.stepwise.core.common.plusDays
import com.stepwise.core.common.startOfMonth
import com.stepwise.core.common.startOfWeek
import com.stepwise.core.common.startOfYear
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

enum class PlanPeriod { DAY, WEEK, MONTH, YEAR }

data class PlanWindow(
    val date: LocalDate,
    val period: PlanPeriod = PlanPeriod.WEEK,
) {
    val range: ClosedRange<LocalDate>
        get() =
            when (period) {
                PlanPeriod.DAY -> date..date
                PlanPeriod.WEEK -> date.startOfWeek().let { it..it.plusDays(DAYS_PER_WEEK - 1) }
                PlanPeriod.MONTH -> date.startOfMonth()..date.endOfMonth()
                PlanPeriod.YEAR -> date.startOfYear()..date.endOfYear()
            }

    fun shift(direction: Int): PlanWindow {
        val next =
            when (period) {
                PlanPeriod.DAY -> date.plusDays(direction)
                PlanPeriod.WEEK -> date.plusDays(direction * DAYS_PER_WEEK)
                PlanPeriod.MONTH -> date.toJavaLocalDate().plusMonths(direction.toLong()).toKotlinLocalDate()
                PlanPeriod.YEAR -> date.toJavaLocalDate().plusYears(direction.toLong()).toKotlinLocalDate()
            }
        return copy(date = next)
    }
}

private const val DAYS_PER_WEEK = 7
