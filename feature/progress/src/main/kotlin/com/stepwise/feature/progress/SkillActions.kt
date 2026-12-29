package com.stepwise.feature.progress

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.AddSkillSourceCommand
import com.stepwise.domain.usecase.AddSkillSourceUseCase
import com.stepwise.domain.usecase.CreateSkillCommand
import com.stepwise.domain.usecase.CreateSkillUseCase
import com.stepwise.domain.usecase.DeleteSkillCommand
import com.stepwise.domain.usecase.DeleteSkillUseCase
import com.stepwise.domain.usecase.EditSkillCommand
import com.stepwise.domain.usecase.EditSkillUseCase
import com.stepwise.domain.usecase.RemoveSkillSourceCommand
import com.stepwise.domain.usecase.RemoveSkillSourceUseCase
import javax.inject.Inject

class SkillActions
    @Inject
    constructor(
        private val createSkill: CreateSkillUseCase,
        private val editSkill: EditSkillUseCase,
        private val deleteSkill: DeleteSkillUseCase,
        private val addSource: AddSkillSourceUseCase,
        private val removeSource: RemoveSkillSourceUseCase,
    ) {
        internal suspend fun create(
            user: UserId,
            title: String,
        ): AppResult<SkillId> = createSkill.execute(CreateSkillCommand(user, title.trim())).map { it.id }

        internal suspend fun rename(
            user: UserId,
            id: SkillId,
            title: String,
        ): AppResult<SkillId?> = editSkill.execute(EditSkillCommand(user, id, title.trim())).map { null }

        internal suspend fun delete(
            user: UserId,
            id: SkillId,
        ): AppResult<SkillId?> = deleteSkill.execute(DeleteSkillCommand(user, id)).map { null }

        internal suspend fun toggle(
            user: UserId,
            id: SkillId,
            source: SkillChoice,
        ): AppResult<SkillId?> =
            if (source.link == null) {
                addSource.execute(AddSkillSourceCommand(user, id, source.kind, source.id)).map { null }
            } else {
                removeSource.execute(RemoveSkillSourceCommand(user, id, source.link)).map { null }
            }
    }
