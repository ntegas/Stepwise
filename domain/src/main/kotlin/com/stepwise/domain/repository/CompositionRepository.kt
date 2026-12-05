package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.UserId
import kotlinx.datetime.TimeZone

interface CompositionRepository {
    suspend fun getAll(userId: UserId): AppResult<List<Composition>>

    suspend fun saveNextRevision(
        userId: UserId,
        compositionId: String,
        kind: CompositionKind,
        title: String,
        placements: List<CompositionPlacement>,
        timeZone: TimeZone,
    ): AppResult<CompositionRevision>
}
