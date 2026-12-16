package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.StepWeekdays
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.json.JSONArray
import org.json.JSONObject
import kotlin.time.Instant

@Entity(
    tableName = "tasks",
    indices = [Index("userId"), Index("goalId"), Index("projectId"), Index("date")],
)
@Suppress("LongParameterList") // A real entity's genuine column count, mirroring core:model's Task.
data class TaskEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val goalId: String?,
    val projectId: String?,
    val lifeAreaId: String?,
    val title: String,
    val date: LocalDate?,
    val time: LocalTime?,
    val deadline: LocalDate?,
    val durationMinutes: Int?,
    val priority: Int?,
    val reminderId: String?,
    val metricId: String?,
    val plannedResult: Double?,
    val goalImpactScore: Int?,
    val archived: Boolean,
    val createdAt: Instant,
    @Embedded val sync: SyncColumns,
    val stepsJson: String? = null,
)

fun TaskEntity.toDomain(): Task {
    val checklist = stepsJson?.takeIf { it.startsWith('{') }?.let(::JSONObject)
    return Task(
        id = TaskId(id),
        userId = UserId(userId),
        goalId = goalId?.let(::GoalId),
        projectId = projectId?.let(::ProjectId),
        lifeAreaId = lifeAreaId?.let(::LifeAreaId),
        title = title,
        date = date,
        time = time,
        deadline = deadline,
        durationMinutes = durationMinutes,
        priority = priority,
        reminderId = reminderId?.let(::ReminderId),
        metricId = metricId?.let(::MetricId),
        plannedResult = plannedResult,
        goalImpactScore = goalImpactScore,
        archived = archived,
        createdAt = createdAt,
        sync = sync.toDomain(),
        steps = decodeTaskSteps(checklist?.getJSONArray("steps") ?: stepsJson?.let(::JSONArray)),
        checklistCompletedOn =
            checklist
                ?.optString("completedOn")
                ?.ifBlank { null }
                ?.let { LocalDate.parse(it) },
        stepChecksByDate = decodeStepChecks(checklist?.optJSONObject("stepChecksByDate")),
    )
}

fun Task.toEntity(): TaskEntity =
    TaskEntity(
        id = id.value,
        userId = userId.value,
        goalId = goalId?.value,
        projectId = projectId?.value,
        lifeAreaId = lifeAreaId?.value,
        title = title,
        date = date,
        time = time,
        deadline = deadline,
        durationMinutes = durationMinutes,
        priority = priority,
        reminderId = reminderId?.value,
        metricId = metricId?.value,
        plannedResult = plannedResult,
        goalImpactScore = goalImpactScore,
        archived = archived,
        createdAt = createdAt,
        sync = sync.toColumns(),
        stepsJson = encodeTaskSteps(steps, checklistCompletedOn, stepChecksByDate),
    )

private fun decodeTaskSteps(steps: JSONArray?): List<TaskStep> {
    if (steps == null) return emptyList()
    return List(steps.length()) { index ->
        val step = steps.getJSONObject(index)
        TaskStep(
            id = step.getString("id"),
            title = step.getString("title"),
            checked = step.optBoolean("checked"),
            weekdayRevisions = decodeStepWeekdays(step.optJSONArray("weekdayRevisions")),
        )
    }
}

private fun decodeStepWeekdays(encoded: JSONArray?): List<StepWeekdays> {
    if (encoded == null) return emptyList()
    return List(encoded.length()) { index ->
        val revision = encoded.getJSONObject(index)
        val days = revision.getJSONArray("days")
        StepWeekdays(
            LocalDate.parse(revision.getString("from")),
            (0 until days.length()).map { DayOfWeek.valueOf(days.getString(it)) }.toSet(),
        )
    }
}

private fun encodeTaskStep(step: TaskStep): JSONObject {
    val encoded = JSONObject().put("id", step.id).put("title", step.title).put("checked", step.checked)
    if (step.weekdayRevisions.isNotEmpty()) {
        val history = JSONArray()
        step.weekdayRevisions.forEach { revision ->
            val days = JSONArray(revision.days.sorted().map { it.name })
            history.put(JSONObject().put("from", revision.from.toString()).put("days", days))
        }
        encoded.put("weekdayRevisions", history)
    }
    return encoded
}

private fun decodeStepChecks(encoded: JSONObject?): Map<LocalDate, Set<String>> {
    if (encoded == null) return emptyMap()
    return encoded.keys().asSequence().associate { date ->
        val ids = encoded.getJSONArray(date)
        LocalDate.parse(date) to (0 until ids.length()).map(ids::getString).toSet()
    }
}

private fun encodeTaskSteps(
    steps: List<TaskStep>,
    completedOn: LocalDate?,
    stepChecksByDate: Map<LocalDate, Set<String>>,
): String? {
    if (steps.isEmpty() && stepChecksByDate.isEmpty()) return null
    val encoded = JSONArray()
    steps.forEach { step ->
        encoded.put(encodeTaskStep(step))
    }
    val checklist = JSONObject().put("steps", encoded)
    if (completedOn != null) checklist.put("completedOn", completedOn.toString())
    if (stepChecksByDate.isNotEmpty()) {
        val checks = JSONObject()
        stepChecksByDate.forEach { (date, ids) -> checks.put(date.toString(), JSONArray(ids)) }
        checklist.put("stepChecksByDate", checks)
    }
    return checklist.toString()
}

@Dao
interface TaskDao {
    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE userId = :userId AND deletedAt IS NULL")
    fun observeAll(userId: String): Flow<List<TaskEntity>>

    // Inbox/Unscheduled (`/DATA_MODEL.md`'s "Inbox, Overdue, Archive" — a view over
    // tasks, not its own table): date IS NULL, not archived, not deleted.
    @Query("SELECT * FROM tasks WHERE userId = :userId AND date IS NULL AND NOT archived AND deletedAt IS NULL")
    fun observeInbox(userId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?
}
