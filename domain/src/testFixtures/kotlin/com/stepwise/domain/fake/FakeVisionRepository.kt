package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.repository.VisionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeVisionRepository : VisionRepository {
    private val visions = MutableStateFlow<Map<String, Vision>>(emptyMap())

    fun seed(vision: Vision) {
        visions.value = visions.value + (vision.id.value to vision)
    }

    fun get(id: VisionId): Vision? = visions.value[id.value]

    override fun observeAll(userId: UserId): Flow<List<Vision>> =
        visions.map { all -> all.values.filter { it.userId == userId && !it.sync.isDeleted } }

    override suspend fun getById(id: VisionId): AppResult<Vision?> = AppResult.Success(visions.value[id.value])

    override suspend fun upsert(vision: Vision): AppResult<Unit> {
        visions.value = visions.value + (vision.id.value to vision)
        return AppResult.Success(Unit)
    }
}
