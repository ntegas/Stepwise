package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import com.stepwise.core.model.weekdaysOn
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.ReminderRepository
import com.stepwise.domain.usecase.CancelReminderUseCase
import com.stepwise.domain.usecase.CreateTaskCommand
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import com.stepwise.domain.usecase.SaveTaskWeekdaysUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.UpsertReminderCommand
import com.stepwise.domain.usecase.forChecklistDay
import com.stepwise.domain.usecase.isEditableTaskWeekdays
import com.stepwise.domain.usecase.nextChecklistScheduleChange
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private const val KEY_TASK_ID = "taskId"

/**
 * Create/Edit Task form (`/ROADMAP.md` DEV-025) — the same shape
 * [ProjectFormViewModel][com.stepwise.feature.goals.ProjectFormViewModel] already established,
 * reused for both Quick Add's "just a title" capture (`/PRODUCT_CANON.md` §17: "Capture now.
 * Organize later.") and Inbox's own full edit affordance ("позже можно добавить дату, связать
 * с Goal/Project, задать priority") — one form, not two, since Quick Add's own entry point never
 * bypasses this screen's validation (it navigates straight into it with every field blank).
 *
 * **Goal/Project "None" actually clears the attachment on save** (`EditTaskCommand.clearGoal`/
 * `clearProject`, DEV-025 review panel, HIGH) — unlike
 * [GoalFormViewModel][com.stepwise.feature.goals.GoalFormViewModel]'s own Life Area/Project
 * picker, which shares the identical "None" chip over the identical null-means-unchanged
 * `EditGoalCommand` convention and does **not** yet clear on save (tracked, disclosed, not
 * fixed here - out of this task's scope; see `PROJECT_STATE.md`'s VERIFICATION DEBT).
 * The task form also supports clearing priority through `EditTaskCommand.clearPriority`.
 */
@Suppress("TooManyFunctions") // One on*Changed handler per form field, plus load/save - the form's genuine surface.
@HiltViewModel
class TaskFormViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this form loads, picks from, or saves to.
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getProjectsUseCase: GetProjectsUseCase,
        private val getTaskByIdUseCase: GetTaskByIdUseCase,
        private val weekdays: SaveTaskWeekdaysUseCase,
        private val editTaskUseCase: EditTaskUseCase,
        private val reminderRepository: ReminderRepository,
        private val scheduleReminderUseCase: ScheduleReminderUseCase,
        private val cancelReminderUseCase: CancelReminderUseCase,
        private val idGenerator: IdGenerator,
        private val setTaskStepChecked: SetTaskStepCheckedUseCase,
    ) : ViewModel() {
        private val editingTaskId: TaskId? = savedStateHandle.get<String>(KEY_TASK_ID)?.let { TaskId(it) }
        private val requestedGoalId = savedStateHandle.get<String>("goalId")?.let(::GoalId)
        private var loadedSteps: List<TaskStep> = emptyList()
        private var loadedStepWeekdays: Map<String, Set<DayOfWeek>>? = null
        private val requestedDay = savedStateHandle.get<String>("occurrenceDate")?.let { LocalDate.parse(it) }
        private var checklistDay: LocalDate? = null
        private var loadedRepeatDays: Set<DayOfWeek> = emptySet()
        private var loadedRepeatTime: String = ""
        private var loadedRepeatRuleId: String? = null

        private val _state =
            MutableStateFlow(
                TaskFormUiState(mode = editingTaskId?.let { TaskFormMode.Edit(it) } ?: TaskFormMode.Create),
            )
        val state: StateFlow<TaskFormUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first() ?: return@launch
                loadPickerOptions(userId)
                editingTaskId?.let { loadExistingTask(it, userId) }
            }
        }

        private suspend fun loadPickerOptions(userId: UserId) {
            val goals = (getGoalsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val projects = (getProjectsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val initialGoalId =
                goals
                    .firstOrNull {
                        editingTaskId == null &&
                            it.id == requestedGoalId &&
                            it.status != LifecycleStatus.ARCHIVED &&
                            !it.sync.isDeleted
                    }?.id
            _state.value = _state.value.copy(goals = goals, projects = projects, goalId = initialGoalId)
        }

        // Ownership is verified centrally by GetTaskByIdUseCase (via TaskAccess), not re-checked
        // here - a Task that doesn't exist and one that belongs to a different user both come
        // back as the same Failure, so the form simply stays blank for both.
        private suspend fun loadExistingTask(
            taskId: TaskId,
            userId: UserId,
        ) {
            when (val result = getTaskByIdUseCase.execute(userId, taskId)) {
                is AppResult.Success -> {
                    val rule = weekdays.currentRule(userId, taskId, TimeZone.currentSystemDefault())
                    val today = setTaskStepChecked.today(TimeZone.currentSystemDefault())
                    checklistDay =
                        if (rule != null && result.value.steps.isNotEmpty()) {
                            setTaskStepChecked.checklistDate(result.value, requestedDay ?: today)
                        } else {
                            null
                        }
                    val available = setTaskStepChecked.canCheck(result.value, checklistDay, today, rule)
                    val display = checklistDay?.let { result.value.forChecklistDay(it) } ?: result.value
                    loadedSteps = display.steps
                    val draft = _state.value.copyFrom(display)
                    loadedRepeatDays = (rule?.pattern as? RecurrencePattern.Weekly)?.daysOfWeek.orEmpty()
                    loadedRepeatTime = if (rule == null) draft.time else rule.time?.toString().orEmpty()
                    loadedRepeatRuleId = rule?.id?.value
                    val next = maxOf(result.value.nextChecklistScheduleChange(today), rule?.startsOn ?: today)
                    val template = result.value.steps
                    loadedStepWeekdays = template.nextStepWeekdays(next, loadedRepeatDays)
                    _state.value =
                        draft.copy(
                            hasRepeatRule = rule != null,
                            checklistDay = checklistDay?.toDisplayString(),
                            canCheckSteps = draft.canCheckSteps && available,
                            repeatDays = loadedRepeatDays,
                            canEditRepeat = rule?.isEditableTaskWeekdays ?: true,
                            time = loadedRepeatTime,
                            stepTemplates = template,
                            stepWeekdays = loadedStepWeekdays,
                            canSetStepWeekdays =
                                !result.value.archived &&
                                    (rule?.isEditableTaskWeekdays ?: true),
                        )
                    loadExistingReminder(result.value.reminderId)
                }
                is AppResult.Failure -> _state.value = _state.value.copy(hasError = true)
            }
        }

        // copyFrom only sets reminderId (Task's own column) - minutesBefore lives on the
        // Reminder row itself, a separate async read, not something copyFrom's pure mapping can do.
        private suspend fun loadExistingReminder(reminderId: ReminderId?) {
            if (reminderId == null) return
            val reminder = (reminderRepository.getById(reminderId) as? AppResult.Success)?.value
            if (reminder != null && !reminder.sync.isDeleted) {
                _state.value = _state.value.copy(reminderMinutesBefore = reminder.minutesBefore)
            }
        }

        internal fun phraseFor(draft: TaskFormUiState): ActionPhrase? =
            draft.suggestPhrase(setTaskStepChecked.today(TimeZone.currentSystemDefault()))

        internal fun applyPhrase(preview: ActionPhrase) {
            val draft = _state.value
            // Confirm the exact calendar date displayed, including across midnight.
            if (!draft.isSubmitting && draft.suggestPhrase(preview.referenceDay) == preview) {
                _state.value =
                    draft.copy(
                        title = preview.title,
                        date = preview.date.toString(),
                        time = preview.time,
                        titleError = false,
                        dateError = false,
                        timeError = false,
                        hasError = false,
                    )
            }
        }

        fun onTitleChanged(value: String) {
            _state.value = _state.value.copy(title = value, titleError = false, hasError = false)
        }

        fun addStep() {
            if (_state.value.hasRepeatRule) return
            updateSteps { it + TaskStep(idGenerator.newId(), "") }
        }

        fun selectRepeatDay(
            day: DayOfWeek,
            selected: Boolean,
        ) {
            val current = _state.value
            if (current.isSubmitting || !current.canEditRepeat) return
            val days = if (selected) current.repeatDays + day else current.repeatDays - day
            _state.value = current.copy(repeatDays = days, repeatError = false, hasError = false)
        }

        fun setStepWeekdays(weekdays: Map<String, Set<DayOfWeek>>) {
            val current = _state.value
            if (current.isSubmitting || !current.canSetStepWeekdays || weekdays.isEmpty()) return
            _state.value =
                current.copy(
                    stepWeekdays = weekdays,
                    repeatDays = weekdays.values.flatten().toSet(),
                    repeatError = false,
                    hasError = false,
                )
        }

        fun renameStep(
            id: String,
            title: String,
        ) {
            updateSteps { steps -> steps.map { if (it.id == id) it.copy(title = title) else it } }
        }

        fun removeStep(id: String) {
            updateSteps { steps -> steps.filterNot { it.id == id } }
        }

        private fun updateSteps(edit: (List<TaskStep>) -> List<TaskStep>) {
            val current = _state.value
            if (current.isSubmitting || current.stepsLocked || current.hasRepeatRule) return
            val edited = edit(current.steps)
            val schedule =
                current.stepWeekdays?.let { days ->
                    edited
                        .associate { step ->
                            step.id to (days[step.id] ?: current.repeatDays)
                        }.takeIf { it.isNotEmpty() }
                }
            _state.value =
                current.copy(
                    steps = edited,
                    canCheckSteps = edited == loadedSteps,
                    hasError = false,
                    stepWeekdays = schedule,
                    repeatDays = schedule?.values?.flatten()?.toSet() ?: current.repeatDays,
                )
        }

        fun checkStep(
            id: String,
            checked: Boolean,
        ) {
            val taskId = editingTaskId ?: return
            val current = _state.value
            // `stepsLocked` is deliberately NOT a guard here - unchecking a completed checklist
            // is the correction path (`SetTaskStepCheckedUseCase.reopenOneOff`/`reopenRecurring`
            // tombstone the recorded Session and reopen it), not a state this screen should
            // refuse to leave.
            if (!current.canCheckSteps || current.isSubmitting) return
            _state.value = current.copy(isSubmitting = true, hasError = false)
            viewModelScope.launch {
                val owner = authRepository.observeUserId().first()
                val result =
                    owner?.let {
                        setTaskStepChecked.execute(
                            it,
                            taskId,
                            id,
                            checked,
                            TimeZone.currentSystemDefault(),
                            checklistDay,
                        )
                    }
                val latest = _state.value
                _state.value =
                    when (result) {
                        is AppResult.Success -> {
                            val day = checklistDay?.let { result.value.forChecklistDay(it) } ?: result.value
                            loadedSteps = day.steps
                            latest.copy(
                                isSubmitting = false,
                                steps = loadedSteps,
                                stepsLocked = day.checklistCompletedOn != null,
                            )
                        }
                        else -> latest.copy(isSubmitting = false, hasError = true)
                    }
            }
        }

        private fun TaskFormUiState.trimmedSteps(): List<TaskStep> = steps.map { it.copy(title = it.title.trim()) }

        fun onDateChanged(value: String) {
            _state.value = _state.value.copy(date = value, dateError = false, hasError = false)
        }

        fun onTimeChanged(value: String) {
            _state.value = _state.value.copy(time = value, timeError = false, hasError = false)
        }

        fun onReminderMinutesBeforeSelected(minutesBefore: Int?) {
            _state.value = _state.value.copy(reminderMinutesBefore = minutesBefore)
        }

        fun onGoalSelected(id: GoalId?) {
            _state.value = _state.value.copy(goalId = id)
        }

        fun onProjectSelected(id: ProjectId?) {
            _state.value = _state.value.copy(projectId = id)
        }

        fun onPriorityChanged(value: String) {
            _state.value = _state.value.copy(priority = value, priorityError = false, hasError = false)
        }

        fun onArchivedChanged(value: Boolean) {
            _state.value = _state.value.copy(archived = value, hasError = false)
        }

        fun save() {
            val current = _state.value
            val missingGoal = requestedGoalId != null && current.goalId == null
            if (current.isSubmitting || missingGoal) {
                if (missingGoal) _state.value = current.copy(hasError = true)
                return
            }
            val result = validateTaskForm(current)
            val validated = result.validated
            val hasUnnamedStep = current.steps.any { it.title.isBlank() }
            val repeatError = current.hasRepeatRule && current.canEditRepeat && current.repeatDays.isEmpty()
            if (validated == null || hasUnnamedStep || repeatError) {
                _state.value =
                    current.copy(
                        titleError = result.titleError,
                        dateError = result.dateError,
                        timeError = result.timeError,
                        priorityError = result.priorityError,
                        showStepErrors = hasUnnamedStep,
                        repeatError = repeatError,
                    )
                return
            }
            _state.value = current.copy(isSubmitting = true, hasError = false)
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    _state.value = _state.value.copy(isSubmitting = false, hasError = true)
                    return@launch
                }
                val saveResult = saveTask(current.mode, validated, current, userId)
                _state.value =
                    when (saveResult) {
                        is AppResult.Success ->
                            _state.value.copy(
                                isSubmitting = false,
                                saved = true,
                                savedWithoutDate = saveResult.value.date == null,
                            )
                        is AppResult.Failure -> _state.value.copy(isSubmitting = false, hasError = true)
                    }
            }
        }

        private suspend fun saveTask(
            mode: TaskFormMode,
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<Task> =
            when (mode) {
                is TaskFormMode.Create -> saveNewTask(validated, current, userId)
                is TaskFormMode.Edit -> saveExistingTask(mode.taskId, validated, current, userId)
            }

        // Create has no TaskId to anchor a Reminder to until the Task itself exists - the Task
        // is created first (never a Reminder with no owner), then a requested Reminder is
        // scheduled against that real id and attached with one follow-up edit. Two writes, not
        // one atomic transaction - the same accepted tradeoff `/PROJECT_STATE.md`'s VERIFICATION
        // DEBT already documents for Task.date + Session (DEV-017), disclosed the same way here
        // rather than silently assumed safe.
        private suspend fun saveNewTask(
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<Task> =
            weekdays
                .create(
                    CreateTaskCommand(
                        userId = userId,
                        title = validated.title,
                        goalId = current.goalId,
                        projectId = current.projectId,
                        date = validated.date,
                        time = validated.time,
                        priority = validated.priority,
                        steps = current.trimmedSteps(),
                    ),
                    current.repeatDays,
                    TimeZone.currentSystemDefault(),
                ).andThen { task -> attachReminderIfRequested(task, validated, current, userId) }

        // A failure here must never fail the overall save (DEV-027 review panel, CRITICAL): the
        // Task write above already committed, so propagating a Failure up to save() would leave
        // state.saved false - the user never navigates away, reasonably retries, and re-runs
        // createTaskUseCase a second time, creating a duplicate Task. The one concretely
        // reachable trigger (a preset whose computed fire time has already passed) is a
        // reminder-specific edge case; the Task itself genuinely saved, so this always returns
        // Success for the Task, silently leaving it without its reminder on this one path -
        // the same "worst case is a reminder that doesn't end up armed" acceptance this task
        // already applies to a denied POST_NOTIFICATIONS permission and a failed boot re-arm.
        private suspend fun attachReminderIfRequested(
            task: Task,
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<Task> {
            val minutesBefore = current.reminderMinutesBefore
            val time = validated.time
            if (minutesBefore == null || time == null) return AppResult.Success(task)
            val result =
                scheduleReminderUseCase
                    .execute(
                        UpsertReminderCommand(
                            userId = userId,
                            ownerType = ReminderOwnerKind.TASK,
                            ownerId = task.id.value,
                            minutesBefore = minutesBefore,
                            timeZone = TimeZone.currentSystemDefault(),
                        ),
                    ).andThen { reminder ->
                        editTaskUseCase.execute(
                            EditTaskCommand(userId = userId, taskId = task.id, reminderId = reminder.id),
                        )
                    }
            return when (result) {
                is AppResult.Success -> result
                is AppResult.Failure -> AppResult.Success(task)
            }
        }

        private suspend fun saveExistingTask(
            taskId: TaskId,
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<Task> {
            val command =
                EditTaskCommand(
                    userId = userId,
                    taskId = taskId,
                    title = validated.title,
                    goalId = current.goalId,
                    clearGoal = current.goalId == null,
                    projectId = current.projectId,
                    clearProject = current.projectId == null,
                    date = validated.date,
                    clearDate = validated.date == null && !current.hasRepeatRule,
                    time = validated.time,
                    priority = validated.priority,
                    archived = current.archived,
                    clearPriority = validated.priority == null,
                    steps = current.trimmedSteps().takeUnless { it == loadedSteps },
                )
            val stepScheduleChanged = current.stepWeekdays != loadedStepWeekdays
            val repeatChanged = current.repeatDays != loadedRepeatDays || current.time != loadedRepeatTime
            val needsScheduleEdit = repeatChanged || stepScheduleChanged
            if (current.canEditRepeat && current.repeatDays.isNotEmpty() && needsScheduleEdit) {
                val zone = TimeZone.currentSystemDefault()
                return weekdays
                    .edit(
                        command,
                        current.repeatDays,
                        zone,
                        loadedRepeatRuleId,
                        current.stepWeekdays.takeIf { stepScheduleChanged },
                    ).andThen { task -> updateRecurringReminder(task, validated, current, userId) }
            }
            return resolveReminderForEdit(taskId, validated, current, userId).andThen { reminder ->
                editTaskUseCase.execute(command.copy(reminderId = reminder.reminderId, clearReminder = reminder.clear))
            }
        }

        private suspend fun updateRecurringReminder(
            task: Task,
            input: ValidatedTaskFormInput,
            draft: TaskFormUiState,
            owner: UserId,
        ): AppResult<Task> {
            val result =
                resolveReminderForEdit(task.id, input, draft, owner).andThen { reminder ->
                    if (reminder.reminderId == task.reminderId && !reminder.clear) {
                        AppResult.Success(task)
                    } else {
                        editTaskUseCase.execute(
                            EditTaskCommand(
                                owner,
                                task.id,
                                reminderId = reminder.reminderId,
                                clearReminder = reminder.clear,
                            ),
                        )
                    }
                }
            return if (result is AppResult.Success) result else AppResult.Success(task)
        }

        /**
         * A Task being edited already has a real id, so - unlike [saveNewTask] - the Reminder
         * side of this save can be fully resolved before the Task write itself: create/update
         * when a `minutesBefore` is picked, cancel when one that existed is removed, or leave
         * untouched when neither changed.
         */
        private suspend fun resolveReminderForEdit(
            taskId: TaskId,
            validated: ValidatedTaskFormInput,
            current: TaskFormUiState,
            userId: UserId,
        ): AppResult<ReminderEditOutcome> {
            val minutesBefore = current.reminderMinutesBefore
            val time = validated.time
            return when {
                minutesBefore != null && time != null ->
                    scheduleReminderUseCase
                        .execute(
                            UpsertReminderCommand(
                                userId = userId,
                                ownerType = ReminderOwnerKind.TASK,
                                ownerId = taskId.value,
                                minutesBefore = minutesBefore,
                                timeZone = TimeZone.currentSystemDefault(),
                                existingReminderId = current.reminderId,
                            ),
                        ).map { reminder -> ReminderEditOutcome(reminderId = reminder.id, clear = false) }
                current.reminderId != null ->
                    cancelReminderUseCase
                        .execute(userId, current.reminderId)
                        .map { ReminderEditOutcome(reminderId = null, clear = true) }
                else -> AppResult.Success(ReminderEditOutcome(reminderId = null, clear = false))
            }
        }
    }

private data class ReminderEditOutcome(
    val reminderId: ReminderId?,
    val clear: Boolean,
)

private fun List<TaskStep>.nextStepWeekdays(
    next: LocalDate,
    fallback: Set<DayOfWeek>,
): Map<String, Set<DayOfWeek>>? =
    takeIf { list -> list.any { it.weekdaysOn(next) != null } }
        ?.associate { step -> step.id to (step.weekdaysOn(next) ?: fallback) }
