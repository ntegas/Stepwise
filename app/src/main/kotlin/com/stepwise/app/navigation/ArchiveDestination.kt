package com.stepwise.app.navigation

import android.net.Uri
import com.stepwise.feature.goals.ArchiveKind

internal fun archiveDestination(
    kind: ArchiveKind,
    id: String,
): String {
    val key = Uri.encode(id)
    return when (kind) {
        ArchiveKind.GOAL -> "goalDetail/$key"
        ArchiveKind.PROJECT -> "projectEdit/$key"
        ArchiveKind.ACTIVITY -> "activityDetail/$key"
        ArchiveKind.HABIT -> "habitDetail/$key"
        ArchiveKind.TASK -> taskEditRoute(id)
        ArchiveKind.AREA -> "lifeAreaEdit/$key"
        ArchiveKind.ROUTINE -> "archiveRoutine/$key"
    }
}
