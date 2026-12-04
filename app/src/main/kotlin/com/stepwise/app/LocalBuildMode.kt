package com.stepwise.app

import com.stepwise.core.network.BuildConfig

/**
 * One centralized read of [BuildConfig.FLAVOR] for "is this the offline, auth-bypassed local
 * testing build" (`dev` flavor; `app/src/dev/...`'s own `AndroidManifest`/strings overrides,
 * [LocalProfileRepository]) — `/DEVELOPMENT_PROTOCOL.md` rule D30 ("one configuration layer for
 * ... local developer flags — never scattered boolean constants") applied to what were four
 * independent `BuildConfig.FLAVOR == "dev"` string comparisons across `RepositoryModule.kt` and
 * `StepwiseNavHost.kt` (DEV-031/DEV-032 review, architecture reviewer, MEDIUM).
 */
internal val isLocalOnlyBuild: Boolean = BuildConfig.FLAVOR == "dev"
