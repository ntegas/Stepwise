package com.stepwise.feature.quickadd

/**
 * `ROUTINE` was removed from this enum by the same Codex batch that renamed `TASK`'s label to
 * "Action"/"Действие" (`/PRODUCT_CANON.md` §36). That removal repeats, verbatim, the exact
 * regression already found and fixed once this project (see `/PROJECT_STATE.md`'s "Quick Add
 * simplification" entry): `RoutineNavGraph.kt`'s `ROUTE_ROUTINE_CREATE` still has no other
 * reachable entry point anywhere in the app - the only remaining path is a detour through a
 * brand-new, still-blank Task/Action form's "Different days for each step" button
 * (`TaskWeekdaysPicker.canStartStepSchedule()`), which a user wanting to create a standalone
 * ritual has no reason to find. Independently confirmed by this project's own internal review
 * panel (design + user-flow reviewers, both flagging it HIGH/CRITICAL) on the batch that removed
 * it. Restored here again for the same reason as last time, until Routine gets its own dedicated
 * creation entry point (e.g. a management list, mirroring Programme's `ROUTE_PROGRAMMES`) - only
 * then should it be removed from Quick Add a third time.
 */
enum class QuickAddType {
    TASK,
    GOAL,
    ROUTINE,
}
