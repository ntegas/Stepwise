package com.stepwise.feature.settings

import com.stepwise.core.model.Activity
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.Habit
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.Task
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The Activity/Habit/Task/Recurrence/Session/GoalActivityLink "execution layer" half of
 * [ExportJsonMapper.kt]'s `toJson()` mappers - split into this second file once that file's
 * function count crossed detekt's TooManyFunctions threshold. [putArray] and [putSync] stay
 * `internal` in the other file rather than duplicated here.
 */
internal fun Activity.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("lifeAreaId", lifeAreaId?.value)
        put("title", title)
        put("icon", icon)
        put("archived", archived)
        putSync(sync)
    }

internal fun Habit.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("activityId", activityId?.value)
        put("title", title)
        put("targetValue", targetValue)
        put("metricId", metricId.value)
        put("reminderId", reminderId?.value)
        put("archived", archived)
        putSync(sync)
    }

internal fun Task.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("goalId", goalId?.value)
        put("projectId", projectId?.value)
        put("lifeAreaId", lifeAreaId?.value)
        put("title", title)
        put("date", date?.toString())
        put("time", time?.toString())
        put("deadline", deadline?.toString())
        put("durationMinutes", durationMinutes)
        put("priority", priority)
        put("reminderId", reminderId?.value)
        put("metricId", metricId?.value)
        put("plannedResult", plannedResult)
        put("goalImpactScore", goalImpactScore)
        put("archived", archived)
        put("createdAt", createdAt.toString())
        putArray("steps", steps) { step ->
            buildJsonObject {
                put("id", step.id)
                put("title", step.title)
                put("checked", step.checked)
            }
        }
        put("checklistCompletedOn", checklistCompletedOn?.toString())
        put(
            "stepChecksByDate",
            buildJsonObject {
                stepChecksByDate.forEach { (date, ids) ->
                    put(date.toString(), buildJsonArray { ids.forEach { add(it) } })
                }
            },
        )
        putSync(sync)
    }

internal fun RecurrenceRule.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("ownerType", ownerType.name)
        put("ownerId", ownerId)
        put("pattern", pattern.toString())
        put("time", time?.toString())
        put("startsOn", startsOn.toString())
        put("endsOn", endsOn?.toString())
        putSync(sync)
    }

internal fun RecurrenceOccurrence.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("recurrenceRuleId", recurrenceRuleId.value)
        put("occurrenceDate", occurrenceDate.toString())
        put("rescheduledToDate", rescheduledToDate?.toString())
        put("skipped", skipped)
        put("sessionId", sessionId?.value)
        putSync(sync)
    }

internal fun Session.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("sourceType", sourceType.name)
        put("sourceId", sourceId)
        put("date", date.toString())
        put("status", status.name)
        put("clientEventId", clientEventId)
        put("notes", notes)
        put("startedAt", startedAt?.toString())
        put("pausedAt", pausedAt?.toString())
        putSync(sync)
    }

internal fun SessionMetricValue.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("sessionId", sessionId.value)
        put("metricId", metricId.value)
        put("plannedValue", plannedValue)
        put("actualValue", actualValue)
        putSync(sync)
    }

internal fun GoalActivityLink.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("sourceType", sourceType.name)
        put("sourceId", sourceId)
        put("goalId", goalId.value)
        put("metricId", metricId.value)
        putSync(sync)
    }
