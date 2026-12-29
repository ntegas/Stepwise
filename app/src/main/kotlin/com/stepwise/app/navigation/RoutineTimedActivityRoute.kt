package com.stepwise.app.navigation

import android.net.Uri
import com.stepwise.feature.activities.ARG_TRACK_ROUTINE_TIME

internal fun routineTimedActivityRoute(activityId: String): String =
    "activityDetail/${Uri.encode(activityId)}?$ARG_TRACK_ROUTINE_TIME=true"
