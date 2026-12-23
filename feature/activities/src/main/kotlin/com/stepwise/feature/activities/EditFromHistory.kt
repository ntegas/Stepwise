package com.stepwise.feature.activities

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.calculation.sessionsExcludedFromCount
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId

// History supplies an optional session id. Never fetch a session by a route argument alone.
internal fun SavedStateHandle.takeSessionToEdit(
    sessions: List<Session>,
    userId: UserId?,
): SessionId? {
    val requested = remove<String>("editSessionId") ?: return null
    return sessions
        .singleOrNull {
            it.id.value == requested &&
                it.userId == userId &&
                !it.sync.isDeleted &&
                it.status !in sessionsExcludedFromCount
        }?.id
}
