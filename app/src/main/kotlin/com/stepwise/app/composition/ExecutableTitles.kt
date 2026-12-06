package com.stepwise.app.composition

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.TaskRepository
import javax.inject.Inject

internal class ExecutableTitles
    @Inject
    constructor(
        private val activities: ActivityRepository,
        private val habits: HabitRepository,
        private val tasks: TaskRepository,
    ) {
        suspend fun title(
            owner: UserId,
            kind: ExecutableKind,
            id: String,
        ): String? =
            when (kind) {
                ExecutableKind.ACTIVITY ->
                    (activities.getById(ActivityId(id)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.HABIT ->
                    (habits.getById(HabitId(id)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.TASK ->
                    (tasks.getById(TaskId(id)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
            }
    }
