package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Activity
import com.stepwise.core.model.Composition
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.Habit
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.Project
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.RoutineDayMove
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.Settings
import com.stepwise.core.model.Task
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.MilestoneRepository
import com.stepwise.domain.repository.ProjectRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.SettingsRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.repository.VisionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.time.Instant

/**
 * Everything "Export Data" (`/PRODUCT_CANON.md` §58, `ADR-021`) hands back - every entity this
 * user actually authored, as plain domain objects. JSON encoding and the `FileProvider` share
 * step both happen above this Use Case (`:feature:settings`), per `ARCHITECTURE.md` §21's own
 * mechanism and this project's "`:domain` stays serialization/Android-framework-agnostic" rule -
 * adding `kotlinx.serialization` to `:core:model` just for this one feature was considered and
 * rejected (`ADR-021`'s own reasoning) as a disproportionate, codebase-wide change for one
 * export action.
 *
 * Deliberately excludes [com.stepwise.core.model.Metric] (a global catalog, not this user's own
 * data - its own KDoc already says so) and [com.stepwise.core.model.WidgetConfiguration]
 * (local-only per-device placement, `ARCHITECTURE.md` §19.10 - exporting it to a JSON file a
 * user might restore on a different device would be actively wrong, the same reasoning that
 * keeps it out of sync entirely).
 */
data class UserDataExport(
    val exportedAt: Instant,
    val visions: List<Vision>,
    val lifeAreas: List<LifeArea>,
    val goals: List<Goal>,
    val milestones: List<Milestone>,
    val projects: List<Project>,
    val activities: List<Activity>,
    val habits: List<Habit>,
    val tasks: List<Task>,
    val recurrenceRules: List<RecurrenceRule>,
    val recurrenceOccurrences: List<RecurrenceOccurrence>,
    val sessions: List<Session>,
    val sessionMetricValues: List<SessionMetricValue>,
    val goalActivityLinks: List<GoalActivityLink>,
    val reminders: List<Reminder>,
    val settings: Settings?,
    val compositions: List<Composition> = emptyList(),
    val routineDayMoves: List<RoutineDayMove> = emptyList(),
)

private class ExportStepFailed(
    val error: AppError,
) : RuntimeException(error.message)

// One repository per exported entity kind - this Use Case's whole job is aggregating all of them.
@Suppress("LongParameterList")
class ExportUserDataUseCase(
    private val visionRepository: VisionRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val goalRepository: GoalRepository,
    private val milestoneRepository: MilestoneRepository,
    private val projectRepository: ProjectRepository,
    private val activityRepository: ActivityRepository,
    private val habitRepository: HabitRepository,
    private val taskRepository: TaskRepository,
    private val recurrenceRuleRepository: RecurrenceRuleRepository,
    private val recurrenceOccurrenceRepository: RecurrenceOccurrenceRepository,
    private val sessionRepository: SessionRepository,
    private val goalActivityLinkRepository: GoalActivityLinkRepository,
    private val reminderRepository: ReminderRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val compositionRepository: CompositionRepository,
) {
    @Suppress("TooGenericExceptionCaught") // Same catch-all shape as runCatchingNetworkCall/runCatchingDatabaseCall.
    suspend fun execute(userId: UserId): AppResult<UserDataExport> =
        try {
            AppResult.Success(buildExport(userId))
        } catch (e: ExportStepFailed) {
            AppResult.Failure(e.error)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Failure(AppError.Database("Export failed: ${e.message}"))
        }

    private suspend fun buildExport(userId: UserId): UserDataExport {
        val goals = goalRepository.observeAll(userId).first()
        val recurrenceRules = recurrenceRuleRepository.observeAll(userId).first()
        val sessions = sessionRepository.observeAll(userId).first()

        return UserDataExport(
            exportedAt = clock.now(),
            visions = visionRepository.observeAll(userId).first(),
            lifeAreas = lifeAreaRepository.observeAll(userId).first(),
            goals = goals,
            milestones = goals.flatMap { milestoneRepository.observeForGoal(it.id).first() },
            projects = projectRepository.observeAll(userId).first(),
            activities = activityRepository.observeAll(userId).first(),
            habits = habitRepository.observeAll(userId).first(),
            tasks = taskRepository.observeAll(userId).first(),
            recurrenceRules = recurrenceRules,
            recurrenceOccurrences =
                recurrenceRules.flatMap { recurrenceOccurrenceRepository.observeForRule(it.id).first() },
            sessions = sessions,
            sessionMetricValues = metricValuesOrFail(userId, sessions),
            goalActivityLinks = goals.flatMap { goalActivityLinkRepository.observeForGoal(it.id).first() },
            reminders = reminderRepository.observeAll(userId).first(),
            settings = settingsOrFail(userId),
            compositions =
                when (val result = compositionRepository.getAll(userId)) {
                    is AppResult.Success -> result.value
                    is AppResult.Failure -> throw ExportStepFailed(result.error)
                },
            routineDayMoves =
                when (val result = compositionRepository.routineDayMoves(userId)) {
                    is AppResult.Success -> result.value
                    is AppResult.Failure -> throw ExportStepFailed(result.error)
                },
        )
    }

    private suspend fun metricValuesOrFail(
        userId: UserId,
        sessions: List<Session>,
    ): List<SessionMetricValue> =
        when (val result = sessionRepository.getMetricValuesForSessions(userId, sessions.map { it.id }.toSet())) {
            is AppResult.Success -> sessions.flatMap { result.value[it.id].orEmpty() }
            is AppResult.Failure -> throw ExportStepFailed(result.error)
        }

    private suspend fun settingsOrFail(userId: UserId): Settings? =
        when (val result = settingsRepository.getByUserId(userId)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> throw ExportStepFailed(result.error)
        }
}
