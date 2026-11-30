package com.stepwise.domain.usecase

import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.UserId
import com.stepwise.core.model.VisionId

/**
 * [visionId] `null` creates a new [com.stepwise.core.model.Vision]; non-null updates the
 * existing one (its [lifeAreaId] is then fixed to whatever it already was — this command
 * cannot re-point an existing Vision at a different Life Area, only edit its [content]).
 * [lifeAreaId] `null` on create means a whole-life Vision, per
 * [com.stepwise.core.model.Vision]'s own KDoc; ignored on update.
 */
data class SaveVisionCommand(
    val userId: UserId,
    val visionId: VisionId? = null,
    val lifeAreaId: LifeAreaId? = null,
    val content: String,
)

data class CreateLifeAreaCommand(
    val userId: UserId,
    val name: String,
    val icon: String? = null,
    val category: String? = null,
)

/**
 * Every field null except [userId]/[lifeAreaId] means "leave unchanged" — the same convention
 * [EditActivityCommand] uses. [sortOrder] is the one field this command can meaningfully set to
 * any value (including values that collide with a sibling Life Area's own order — the UI layer
 * is responsible for computing a sensible new ordering for every affected row, the same
 * reorder-by-recomputing-every-row approach a drag-and-drop list needs regardless of how the
 * write itself is shaped).
 *
 * **Disclosed limitation**: [icon]/[category] can be set but never explicitly cleared back to
 * `null` through this command once a value is attached — the same limitation
 * [EditActivityCommand]'s own KDoc discloses for its own nullable fields.
 */
data class EditLifeAreaCommand(
    val userId: UserId,
    val lifeAreaId: LifeAreaId,
    val name: String? = null,
    val icon: String? = null,
    val category: String? = null,
    val sortOrder: Int? = null,
    val archived: Boolean? = null,
)
