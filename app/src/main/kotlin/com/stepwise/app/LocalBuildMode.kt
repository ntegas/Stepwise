package com.stepwise.app

import com.stepwise.core.network.BuildConfig

/** Controls shared navigation and settings in the offline dev variant. */
internal val isLocalOnlyBuild: Boolean = BuildConfig.FLAVOR == "dev"
