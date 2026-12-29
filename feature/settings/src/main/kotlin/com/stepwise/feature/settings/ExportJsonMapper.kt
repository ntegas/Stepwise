package com.stepwise.feature.settings

import com.stepwise.core.model.Goal
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.Project
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Vision
import com.stepwise.domain.usecase.UserDataExport
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Converts [UserDataExport]'s plain domain-object lists into one JSON tree, the one place this
 * module does the serialization step `ExportUserDataUseCase`'s own KDoc deliberately left to
 * `:feature:settings` (`ADR-021`: adding `kotlinx.serialization` annotations to every entity in
 * `:core:model` for one feature was considered and rejected). Hand-mapped field by field rather
 * than `@Serializable` data classes - fewer moving parts than declaring a parallel DTO hierarchy
 * for 15 entity kinds, and this mapping only ever runs one way (export, not re-import - `ADR-021`
 * point 3 never promised round-tripping).
 *
 * The Activity/Habit/Task/Recurrence/Session/GoalActivityLink "execution layer" mappers live in
 * [ExportJsonMapperExecution.kt] - split out once this file crossed detekt's TooManyFunctions
 * threshold, along the same Life Plan vs. Execution layer line `/ARCHITECTURE.md` already draws.
 */
internal fun UserDataExport.toJson(): JsonObject =
    buildJsonObject {
        put("exportedAt", exportedAt.toString())
        putArray("visions", visions) { it.toJson() }
        putArray("lifeAreas", lifeAreas) { it.toJson() }
        putArray("goals", goals) { it.toJson() }
        putArray("milestones", milestones) { it.toJson() }
        putArray("projects", projects) { it.toJson() }
        putArray("activities", activities) { it.toJson() }
        putArray("habits", habits) { it.toJson() }
        putArray("tasks", tasks) { it.toJson() }
        putArray("recurrenceRules", recurrenceRules) { it.toJson() }
        putArray("recurrenceOccurrences", recurrenceOccurrences) { it.toJson() }
        putArray("sessions", sessions) { it.toJson() }
        putArray("sessionMetricValues", sessionMetricValues) { it.toJson() }
        putArray("goalActivityLinks", goalActivityLinks) { it.toJson() }
        putArray("reminders", reminders) { it.toJson() }
        putArray("compositions", compositions) { it.toJson() }
        putArray("routineDayMoves", routineDayMoves) { it.toJson() }
        put("settings", settings?.toJson() ?: JsonNull)
    }

internal inline fun <T> JsonObjectBuilder.putArray(
    key: String,
    items: List<T>,
    toJson: (T) -> JsonObject,
) {
    put(key, buildJsonArray { items.forEach { add(toJson(it)) } })
}

internal fun JsonObjectBuilder.putSync(sync: SyncMetadata) {
    put("updatedAt", sync.updatedAt.toString())
    put("version", sync.version)
    put("deletedAt", sync.deletedAt?.toString())
}

private fun Vision.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("lifeAreaId", lifeAreaId?.value)
        put("content", content)
        putSync(sync)
    }

private fun LifeArea.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("name", name)
        put("icon", icon)
        put("category", category)
        put("sortOrder", sortOrder)
        put("archived", archived)
        putSync(sync)
    }

private fun Goal.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("lifeAreaId", lifeAreaId?.value)
        put("projectId", projectId?.value)
        put("title", title)
        put("type", type.name)
        put("progressMode", progressMode.name)
        put("targetValue", targetValue)
        put("unit", unit)
        put("deadline", deadline?.toString())
        put("priority", priority)
        put("category", category)
        put("description", description)
        put("status", status.name)
        put("createdAt", createdAt.toString())
        putSync(sync)
    }

private fun Milestone.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("goalId", goalId.value)
        put("title", title)
        put("sortOrder", sortOrder)
        put("weight", weight)
        put("isBinary", isBinary)
        put("completed", completed)
        put("progressPercent", progressPercent)
        putSync(sync)
    }

private fun Project.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("goalId", goalId?.value)
        put("lifeAreaId", lifeAreaId?.value)
        put("title", title)
        put("archived", archived)
        putSync(sync)
    }

private fun Reminder.toJson(): JsonObject =
    buildJsonObject {
        put("id", id.value)
        put("ownerType", ownerType.name)
        put("ownerId", ownerId)
        put("minutesBefore", minutesBefore)
        putSync(sync)
    }

private fun Settings.toJson(): JsonObject =
    buildJsonObject {
        put("language", language)
        put("units", units.name)
        put("currency", currency)
        put("theme", theme.name)
        put("notificationsEnabled", notificationsEnabled)
        put("widgetDetailLevel", widgetDetailLevel.name)
        putSync(sync)
    }
