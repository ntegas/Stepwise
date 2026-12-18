package com.stepwise.domain.usecase

import com.stepwise.core.model.TodayItem
import kotlinx.datetime.LocalDate

/** Historical checks are visible in both agendas. A recurring checklist belongs to its original day. */
fun TodayItem.canCheckInline(today: LocalDate): Boolean =
    checklistSteps.isNotEmpty() &&
        (recurrenceRuleId == null || (checklistUsesWeeklyRule && occurrenceDate == today && date == today))
