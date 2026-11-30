package com.stepwise.feature.vision

import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.VisionId

/**
 * `:feature:vision`'s own Vision edit state. [lifeAreaId] `null` means the whole-life Vision
 * (`/DATA_MODEL.md`); [lifeAreaName] is only populated for a per-area Vision, to title the screen
 * with that area's own name rather than a generic label. [existingVisionId] is `null` until a
 * prior Vision for this target is loaded — carried separately from [lifeAreaId] because
 * [com.stepwise.domain.usecase.SaveVisionCommand.visionId] is what actually distinguishes a
 * create from an edit, not which target the Vision is for.
 */
data class VisionFormUiState(
    val lifeAreaId: LifeAreaId? = null,
    val lifeAreaName: String? = null,
    val existingVisionId: VisionId? = null,
    val content: String = "",
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val saved: Boolean = false,
)
