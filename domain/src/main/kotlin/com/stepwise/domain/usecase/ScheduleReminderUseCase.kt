package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.repository.ReminderScheduler
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val RANGE_DAYS = 400

/**
 * Creates/updates a [Reminder] and arms it, or re-arms an existing one unchanged (`ADR-019`,
 * DEV-027) - the one entry point both paths share (`ARCHITECTURE.md` §19.3's own "one entry
 * point" principle, applied here to reminder scheduling): [execute] (a user set/changed a
 * reminder in Task/Habit Form) and [rearm] (the alarm-fired receiver rolling a recurring
 * reminder to its next occurrence; [RescheduleAllRemindersUseCase]'s post-boot re-arm) both
 * resolve the *same* anchor-resolution logic ([resolveFiresAt]) rather than each re-deriving it,
 * closing off the exact "two places compute the same formula" risk DEV-026 review just found
 * for a different Use Case pair.
 *
 * **Anchor resolution (`ADR-019` points 2-3)**: a live [com.stepwise.core.model.RecurrenceRule]
 * for this owner means the anchor is `(next occurrence date, rule.time)`, found over the next
 * [RANGE_DAYS] days (covering even a yearly `Custom` pattern) using the same
 * [ResolveOccurrencesUseCase] every other recurring-item reader already calls, so a rescheduled
 * or skipped occurrence is never reminded on its old/skipped date - only its `skipped` flag is
 * checked, not completion status (a reminder can still fire for an occurrence already completed
 * early; disclosed as `/PROJECT_STATE.md` VERIFICATION DEBT, not fixed here). No rule means a
 * one-off owner (Task only - a Habit always has one): the anchor is `(Task.date, Task.time)`.
 * Either path fails with a named [AppError.Domain] if the anchor has no time at all, rather than
 * defaulting to an invented hour (`ADR-019` point 3).
 */
@Suppress("LongParameterList") // One collaborator per thing anchor resolution + scheduling needs - see KDoc.
class ScheduleReminderUseCase(
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val taskRepository: TaskRepository,
    private val habitRepository: HabitRepository,
    private val recurrenceRuleRepository: RecurrenceRuleRepository,
    private val resolveOccurrencesUseCase: ResolveOccurrencesUseCase,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(command: UpsertReminderCommand): AppResult<Reminder> =
        verifyOwner(command.userId, command.ownerType, command.ownerId).andThen {
            loadExistingReminder(command).andThen { existing ->
                val reminder = buildReminder(command, existing)
                resolveFiresAt(reminder, command.timeZone).andThen { firesAt ->
                    reminderRepository.upsert(reminder).andThen {
                        reminderScheduler.schedule(reminder, firesAt)
                        AppResult.Success(reminder)
                    }
                }
            }
        }

    // DEV-027 review panel, HIGH: a caller-supplied existingReminderId must be verified owned by
    // this user before buildReminder reuses its id - otherwise a future caller passing another
    // user's (or an attacker-controlled) reminder id would silently hijack that row, the same
    // "caller-supplied id trusted without an ownership check" bug class this codebase already
    // found and fixed once for a sibling Use Case (see ResolveOccurrencesUseCase's own history).
    private suspend fun loadExistingReminder(command: UpsertReminderCommand): AppResult<Reminder?> {
        val existingId = command.existingReminderId ?: return AppResult.Success(null)
        return ReminderAccess.verifyOwnedReminder(reminderRepository, command.userId, existingId)
    }

    suspend fun rearm(
        userId: UserId,
        reminderId: ReminderId,
        timeZone: TimeZone,
    ): AppResult<Unit> =
        ReminderAccess.verifyOwnedReminder(reminderRepository, userId, reminderId).andThen { reminder ->
            resolveFiresAt(reminder, timeZone).andThen { firesAt ->
                reminderScheduler.schedule(reminder, firesAt)
                AppResult.Success(Unit)
            }
        }

    private suspend fun verifyOwner(
        userId: UserId,
        ownerType: ReminderOwnerKind,
        ownerId: String,
    ): AppResult<Unit> =
        when (ownerType) {
            ReminderOwnerKind.TASK -> TaskAccess.verifyOwnedTask(taskRepository, userId, TaskId(ownerId)).map { }
            ReminderOwnerKind.HABIT -> HabitAccess.verifyOwnedHabit(habitRepository, userId, HabitId(ownerId)).map { }
        }

    // DEV-027 review panel, MEDIUM: on update, preserve the existing row's sync lineage (bump
    // updatedAt, keep version as the monotonic counter SyncMetadata's own KDoc requires) instead
    // of fabricating a fresh version=1 every time - the same convention EditTaskUseCase.applyEdits
    // already follows for an in-place edit (`existing.sync.copy(updatedAt = clock.now())`).
    private fun buildReminder(
        command: UpsertReminderCommand,
        existing: Reminder?,
    ): Reminder =
        Reminder(
            id = existing?.id ?: ReminderId(idGenerator.newId()),
            userId = command.userId,
            ownerType = command.ownerType,
            ownerId = command.ownerId,
            minutesBefore = command.minutesBefore,
            sync =
                existing?.sync?.copy(updatedAt = clock.now())
                    ?: SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
        )

    private suspend fun resolveFiresAt(
        reminder: Reminder,
        timeZone: TimeZone,
    ): AppResult<Instant> {
        val liveRules =
            recurrenceRuleRepository
                .observeForOwner(reminder.ownerType.toExecutableKind(), reminder.ownerId)
                .first()
                .filter { it.userId == reminder.userId && !it.sync.isDeleted }
        return if (liveRules.isNotEmpty()) {
            resolveRecurringAnchors(liveRules, reminder, timeZone)
        } else {
            resolveOneOffAnchor(reminder, timeZone)
        }
    }

    private suspend fun resolveRecurringAnchors(
        rules: List<RecurrenceRule>,
        reminder: Reminder,
        timeZone: TimeZone,
    ): AppResult<Instant> {
        var earliest: Instant? = null
        for (rule in rules) {
            val time = rule.time ?: continue
            when (val result = resolveRecurringAnchor(rule.id, time, reminder, timeZone)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    val candidate = result.value
                    if (candidate != null) earliest = minOf(earliest ?: candidate, candidate)
                }
            }
        }
        val firesAt = earliest
        return if (firesAt == null) {
            AppResult.Failure(AppError.Domain("No future timed occurrence found to anchor this reminder to"))
        } else {
            AppResult.Success(firesAt)
        }
    }

    private suspend fun resolveRecurringAnchor(
        ruleId: RecurrenceRuleId,
        ruleTime: LocalTime,
        reminder: Reminder,
        timeZone: TimeZone,
    ): AppResult<Instant?> {
        val now = clock.now()
        val today = now.toLocalDateTime(timeZone).date
        val range = today..today.plusDays(RANGE_DAYS)
        return resolveOccurrencesUseCase.execute(reminder.userId, ruleId, range).map { occurrences ->
            occurrences
                .filterNot { it.skipped }
                .map { LocalDateTime(it.displayDate, ruleTime).toInstant(timeZone) }
                .map { it - reminder.minutesBefore.minutes }
                .filter { it > now }
                .minOrNull()
        }
    }

    private suspend fun resolveOneOffAnchor(
        reminder: Reminder,
        timeZone: TimeZone,
    ): AppResult<Instant> {
        if (reminder.ownerType != ReminderOwnerKind.TASK) {
            return AppResult.Failure(AppError.Domain("Habit has no recurrence rule to anchor a reminder to"))
        }
        return taskRepository.getById(TaskId(reminder.ownerId)).andThen { task ->
            val date = task?.date
            val time = task?.time
            if (task == null || date == null || time == null) {
                AppResult.Failure(AppError.Domain("Reminder requires a scheduled date and time"))
            } else {
                val firesAt = LocalDateTime(date, time).toInstant(timeZone) - reminder.minutesBefore.minutes
                if (firesAt <= clock.now()) {
                    AppResult.Failure(AppError.Domain("Reminder time has already passed"))
                } else {
                    AppResult.Success(firesAt)
                }
            }
        }
    }
}

private fun ReminderOwnerKind.toExecutableKind(): ExecutableKind =
    when (this) {
        ReminderOwnerKind.TASK -> ExecutableKind.TASK
        ReminderOwnerKind.HABIT -> ExecutableKind.HABIT
    }

/**
 * @param existingReminderId null creates a new [Reminder]; non-null updates that row in place
 *   (same id, fresh [Reminder.minutesBefore]) rather than ever creating a second row for one
 *   Task/Habit owner.
 */
data class UpsertReminderCommand(
    val userId: UserId,
    val ownerType: ReminderOwnerKind,
    val ownerId: String,
    val minutesBefore: Int,
    val timeZone: TimeZone,
    val existingReminderId: ReminderId? = null,
)
