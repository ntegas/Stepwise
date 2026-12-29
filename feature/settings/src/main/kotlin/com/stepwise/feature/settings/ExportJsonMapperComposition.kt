package com.stepwise.feature.settings

import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.RoutineDayMove
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun Composition.toJson(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("kind", kind.name)
        put("archived", archived)
        put("goalId", goalId?.value)
        put("projectId", projectId?.value)
        putArray("archivePeriods", archivePeriods) { period ->
            buildJsonObject {
                put("from", period.from.toString())
                put("resumedOn", period.resumedOn?.toString())
            }
        }
        putArray("revisions", revisions) { it.toJson() }
    }

private fun CompositionRevision.toJson(): JsonObject =
    buildJsonObject {
        put("effectiveOn", effectiveOn.toString())
        put("title", title)
        putArray("placements", placements) { it.toJson() }
    }

private fun CompositionPlacement.toJson(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("sourceType", sourceType.name)
        put("sourceId", sourceId)
        put("recurrenceRuleId", ruleId?.value)
        put("pattern", pattern?.toString())
        put("startsOn", startsOn?.toString())
        put("endsOn", endsOn?.toString())
        put("time", time?.toString())
        put("timeTracking", timeTracking.name)
        put("plannedMinutes", plannedMinutes)
    }

internal fun RoutineDayMove.toJson(): JsonObject =
    buildJsonObject {
        put("routineId", routineId)
        put("from", from.toString())
        put("to", to.toString())
        put("title", title)
        putArray("steps", steps) { it.toJson() }
    }
