package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import kotlinx.datetime.TimeZone

class FakeCompositionRepository(
    private val byOwner: Map<UserId, List<Composition>> = emptyMap(),
) : CompositionRepository {
    override suspend fun getAll(userId: UserId): AppResult<List<Composition>> =
        AppResult.Success(byOwner[userId].orEmpty())

    override suspend fun saveNextRevision(
        userId: UserId,
        compositionId: String,
        kind: CompositionKind,
        title: String,
        placements: List<CompositionPlacement>,
        timeZone: TimeZone,
    ): AppResult<CompositionRevision> = error("This test fixture only supports reading compositions")
}
