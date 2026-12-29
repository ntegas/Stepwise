package com.stepwise.app.calendar

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal sealed interface CalendarStatus {
    data object Available : CalendarStatus

    data object Linked : CalendarStatus

    data object Paused : CalendarStatus

    data class Conflict(
        val stepwise: LocalDate?,
        val phone: LocalDate,
    ) : CalendarStatus
}

internal data class CalendarItem(
    val task: Task,
    val status: CalendarStatus,
)

private data class OwnerConflicts(
    val owner: UserId,
    val tasks: Set<TaskId>,
)

internal data class CalendarOverview(
    val calendars: List<PhoneCalendar> = emptyList(),
    val selected: PhoneCalendar? = null,
    val items: List<CalendarItem> = emptyList(),
    val hasPermission: Boolean = false,
)

@Singleton
@Suppress("LongParameterList") // One integration boundary reads Android, owner, and canonical task scheduling.
internal class TaskCalendarSync
    @Inject
    constructor(
        private val provider: PhoneCalendarProvider,
        private val links: CalendarLinks,
        private val auth: AuthRepository,
        private val tasks: TaskRepository,
        private val rules: RecurrenceRuleRepository,
        private val editTask: EditTaskUseCase,
        private val transaction: CompositionBatchTransaction,
        private val reminders: ScheduleReminderUseCase,
    ) {
        private val lock = Mutex()

        @Volatile
        var editedTask: TaskId? = null
        private val mutableConflicts = MutableStateFlow<OwnerConflicts?>(null)
        val conflicts =
            combine(auth.observeUserId(), mutableConflicts) { owner, state ->
                state?.takeIf { it.owner == owner }?.tasks.orEmpty()
            }

        suspend fun refresh(): CalendarOverview =
            serialized {
                val owner = auth.observeUserId().first()
                if (owner == null) {
                    mutableConflicts.value = null
                    return@serialized CalendarOverview()
                }
                val allowed = provider.hasPermission
                val calendars = if (allowed) safely(emptyList()) { provider.writableCalendars() } else emptyList()
                val selected = links.getSelection(owner)
                val tracked = links.all(owner).associateBy { it.task }
                val recurring =
                    rules
                        .observeAll(owner)
                        .first()
                        .filter { it.ownerType == ExecutableKind.TASK && !it.sync.isDeleted }
                        .mapTo(mutableSetOf()) { it.ownerId }
                val items =
                    tasks
                        .observeAll(owner)
                        .first()
                        .filter {
                            it.userId == owner && !it.archived && !it.sync.isDeleted && it.id.value !in recurring
                        }.filter { it.date != null || it.id in tracked }
                        .sortedBy { it.title }
                        .map { task -> item(owner, task, tracked[task.id], calendars) }
                if (auth.observeUserId().first() != owner) return@serialized CalendarOverview()
                val conflictingTasks =
                    items.filter { it.status is CalendarStatus.Conflict }.mapTo(
                        mutableSetOf(),
                    ) { it.task.id }
                mutableConflicts.value = OwnerConflicts(owner, conflictingTasks)
                CalendarOverview(calendars, calendars.firstOrNull { it.matches(selected) }, items, allowed)
            }

        private suspend fun item(
            owner: UserId,
            task: Task,
            link: CalendarLink?,
            calendars: List<PhoneCalendar>,
        ): CalendarItem {
            val status =
                when {
                    link == null -> CalendarStatus.Available
                    task.id == editedTask -> CalendarStatus.Paused
                    calendars.none { it.matches(link.calendar) } -> CalendarStatus.Paused
                    else -> safely<CalendarStatus>(CalendarStatus.Paused) { reconcile(owner, link, task) }
                }
            val latest =
                if (status == CalendarStatus.Linked) {
                    (tasks.getById(task.id) as? AppResult.Success)?.value
                } else {
                    null
                }
            return CalendarItem(latest ?: task, status)
        }

        suspend fun refreshLinked() {
            if (!provider.hasPermission) {
                mutableConflicts.value = null
                return
            }
            val hasLinks =
                serialized {
                    safely(false) {
                        auth.observeUserId().first()?.let { links.all(it).isNotEmpty() } == true
                    }
                }
            if (hasLinks) safely(Unit) { refresh() } else mutableConflicts.value = null
        }

        suspend fun connect(
            taskId: TaskId,
            calendar: PhoneCalendar,
            enteredMinutes: Int?,
        ): Boolean =
            serialized {
                safely(false) {
                    val owner = checkNotNull(auth.observeUserId().first())
                    val task = requireEligibleTask(owner, taskId)
                    check(editedTask != taskId)
                    val date = checkNotNull(task.date)
                    check(provider.hasPermission && provider.writableCalendars().any { it.matches(calendar) })
                    check(links.all(owner).none { it.task == taskId })
                    val minutes =
                        task.time?.let {
                            checkNotNull(task.durationMinutes?.takeIf { it > 0 } ?: enteredMinutes).also { m ->
                                check(
                                    m > 0,
                                )
                            }
                        }
                    val link =
                        CalendarLink(
                            taskId,
                            calendar,
                            "stepwise://calendar/${UUID.randomUUID()}",
                            ZoneId.systemDefault().id,
                            minutes,
                            task.time,
                            date,
                        )
                    val insert = provider.prepareInsert(link, task)
                    links.select(owner, calendar)
                    links.put(owner, link)
                    check(auth.observeUserId().first() == owner)
                    val insertedId = provider.insert(insert)
                    links.put(owner, link.copy(event = insertedId))
                    val event = provider.read(link).single()
                    check(event.id == insertedId && event.date == date)
                    true
                }
            }

        suspend fun resolve(
            taskId: TaskId,
            conflict: CalendarStatus.Conflict,
            usePhoneDate: Boolean,
        ): Boolean =
            serialized {
                safely(false) {
                    val owner = checkNotNull(auth.observeUserId().first())
                    val link = links.all(owner).single { it.task == taskId }
                    val task = requireEligibleTask(owner, taskId)
                    check(task.time == link.time)
                    check(provider.hasPermission && provider.writableCalendars().any { it.matches(link.calendar) })
                    val event = provider.read(link).single()
                    check(link.event == event.id && task.date == conflict.stepwise && event.date == conflict.phone)
                    if (usePhoneDate) {
                        importDate(owner, task, event.date)
                        links.put(owner, link.copy(date = event.date))
                    } else {
                        pushDate(owner, link, event, task)
                    }
                    true
                }
            }

        private suspend fun reconcile(
            owner: UserId,
            link: CalendarLink,
            task: Task,
        ): CalendarStatus {
            check(task.date == null || task.time == link.time)
            val events = provider.read(link)
            check(events.size <= 1)
            val event = events.singleOrNull()
            val localDate = task.date
            val localChanged = localDate != link.date
            return when {
                event == null && (link.event == null || provider.hasLiveRow(link)) -> CalendarStatus.Paused
                event == null -> {
                    links.remove(owner, task.id)
                    CalendarStatus.Available
                }
                link.event == null -> {
                    check(event.date == link.date)
                    links.put(owner, link.copy(event = event.id))
                    CalendarStatus.Linked
                }
                link.event != event.id -> CalendarStatus.Paused
                localDate == event.date -> {
                    if (localChanged) links.put(owner, link.copy(date = event.date))
                    CalendarStatus.Linked
                }
                localChanged && event.date != link.date -> CalendarStatus.Conflict(localDate, event.date)
                localChanged -> pushDate(owner, link, event, task)
                else -> {
                    importDate(owner, task, event.date)
                    links.put(owner, link.copy(date = event.date))
                    CalendarStatus.Linked
                }
            }
        }

        private suspend fun pushDate(
            owner: UserId,
            link: CalendarLink,
            event: CalendarEvent,
            snapshot: Task,
        ): CalendarStatus {
            val task = requireEligibleTask(owner, snapshot.id)
            check(editedTask != task.id)
            check(task.date == snapshot.date && task.time == snapshot.time)
            val date = task.date
            return if (date == null) {
                provider.delete(link, event)
                check(provider.read(link).isEmpty())
                links.remove(owner, task.id)
                CalendarStatus.Available
            } else {
                provider.move(link, event, task)
                val moved = provider.read(link).single()
                check(moved.id == event.id && moved.date == date)
                links.put(owner, link.copy(date = date))
                CalendarStatus.Linked
            }
        }

        private suspend fun importDate(
            owner: UserId,
            snapshot: Task,
            date: LocalDate,
        ) {
            val result =
                transaction.run {
                    val latest = requireEligibleTask(owner, snapshot.id)
                    if (latest.id == editedTask || latest.date != snapshot.date || latest.time != snapshot.time) {
                        AppResult.Failure(AppError.Validation("Task schedule changed", "date"))
                    } else {
                        editTask.execute(EditTaskCommand(userId = owner, taskId = latest.id, date = date))
                    }
                }
            check(result is AppResult.Success && result.value.date == date)
            result.value.reminderId?.let { reminders.rearm(owner, it, TimeZone.currentSystemDefault()) }
        }

        private suspend fun requireEligibleTask(
            owner: UserId,
            id: TaskId,
        ): Task {
            check(auth.observeUserId().first() == owner)
            val task = checkNotNull((tasks.getById(id) as? AppResult.Success)?.value)
            check(task.userId == owner && !task.archived && !task.sync.isDeleted)
            check(
                rules.observeForOwner(ExecutableKind.TASK, id.value).first().none {
                    it.userId == owner &&
                        !it.sync.isDeleted
                },
            )
            return task
        }

        private suspend fun <T> serialized(block: suspend () -> T): T =
            withContext(Dispatchers.IO) {
                lock.withLock { block() }
            }
    }

private suspend fun <T> safely(
    fallback: T,
    block: suspend () -> T,
): T =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        fallback
    }
