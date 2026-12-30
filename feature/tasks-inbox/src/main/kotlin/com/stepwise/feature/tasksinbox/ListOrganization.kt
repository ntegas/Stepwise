package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow

data class ListOrganization(
    val groups: Map<String, String> = emptyMap(),
    val membership: Map<String, String> = emptyMap(),
    val pinned: Set<String> = emptySet(),
)

/** Device-local presentation settings for existing lists, scoped to their owner. */
interface ListOrganizationStore {
    fun observe(owner: UserId): Flow<ListOrganization>

    fun update(
        owner: UserId,
        change: (ListOrganization) -> ListOrganization,
    )
}

internal class ListOrganizationActions(
    val editGroup: (String?) -> Unit,
    val removeGroup: (String) -> Unit,
    val moveToGroup: (String?) -> Unit,
    val togglePin: () -> Unit,
)

internal fun listOrganizationActions(
    model: TaskListsViewModel,
    editGroup: (String?) -> Unit,
): ListOrganizationActions =
    ListOrganizationActions(
        editGroup = editGroup,
        removeGroup = model::removeGroup,
        moveToGroup = model::moveToGroup,
        togglePin = model::togglePin,
    )
