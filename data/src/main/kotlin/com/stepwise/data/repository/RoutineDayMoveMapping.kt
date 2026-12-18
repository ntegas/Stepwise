package com.stepwise.data.repository

import com.stepwise.core.database.RoutineDayMoveEntity
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RoutineDayMove
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalTime
import org.json.JSONArray
import org.json.JSONObject

internal fun RoutineDayMove.toEntity(owner: UserId): RoutineDayMoveEntity {
    val steps = JSONArray()
    for (step in this.steps) {
        steps.put(
            JSONObject()
                .put("id", step.id)
                .put("sourceId", step.sourceId)
                .put("time", step.time?.toString())
                .put("tracking", step.timeTracking.name)
                .put("minutes", step.plannedMinutes),
        )
    }
    return RoutineDayMoveEntity(owner.value, routineId, from, to, title, steps.toString())
}

internal fun RoutineDayMoveEntity.toDomain(): RoutineDayMove {
    val steps = JSONArray(stepsJson)
    return RoutineDayMove(
        compositionId,
        fromDate,
        toDate,
        title,
        List(steps.length()) { index ->
            val step = steps.getJSONObject(index)
            CompositionPlacement(
                id = step.getString("id"),
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = step.getString("sourceId"),
                ruleId = null,
                pattern = null,
                startsOn = toDate,
                endsOn = null,
                time = if (step.isNull("time")) null else LocalTime.parse(step.getString("time")),
                timeTracking = RoutineTimeTracking.valueOf(step.getString("tracking")),
                plannedMinutes = if (step.isNull("minutes")) null else step.getInt("minutes"),
            )
        },
    )
}
