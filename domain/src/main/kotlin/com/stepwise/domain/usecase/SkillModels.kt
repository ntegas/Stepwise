package com.stepwise.domain.usecase

import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.UserId

data class CreateSkillCommand(
    val userId: UserId,
    val title: String,
)

data class EditSkillCommand(
    val userId: UserId,
    val skillId: SkillId,
    val title: String,
)

data class DeleteSkillCommand(
    val userId: UserId,
    val skillId: SkillId,
)

data class AddSkillSourceCommand(
    val userId: UserId,
    val skillId: SkillId,
    val sourceKind: SkillSourceKind,
    val sourceId: String,
)

data class RemoveSkillSourceCommand(
    val userId: UserId,
    val skillId: SkillId,
    val skillSourceId: SkillSourceId,
)
