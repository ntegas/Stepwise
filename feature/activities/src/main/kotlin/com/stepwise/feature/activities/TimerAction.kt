package com.stepwise.feature.activities

/**
 * The Timer's own Start/Pause/Resume/Stop/Save/Cancel actions (`/ROADMAP.md` DEV-026,
 * `ADR-018`), bundled into one callback at the UI layer rather than six separate lambdas -
 * `ActivityDetailScreen`'s parameter list is already large (one callback per existing
 * dialog/lifecycle action); a sealed action type keeps Timer's addition to +1 parameter at every
 * composable layer instead of +6.
 */
sealed interface TimerAction {
    data object Start : TimerAction

    data object Pause : TimerAction

    data object Resume : TimerAction

    /**
     * Freezes elapsed time - domain-identical to [Pause] (both call `PauseTimerUseCase`,
     * `ADR-018`); kept as its own action only to let "I'm pausing briefly" and "I'm done, let
     * me wrap up" read differently to the user, since the resulting controls are the same
     * either way (DEV-026 review, design + user-flow reviewers).
     */
    data object Stop : TimerAction

    data object Save : TimerAction

    data object Cancel : TimerAction
}
