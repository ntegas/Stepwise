package com.stepwise.feature.quickadd

/**
 * `/PRODUCT_CANON.md` §36 names Task, Goal, Activity, Habit, Session, Project, Note/Idea as
 * Quick Add's base actions.
 *
 * **Disclosed v1 scope, same autonomous-decision-disclosure class as DEV-025's other narrow-scope
 * calls**: [Session] and Note/Idea are both left out here. Session has no title field of its own
 * to capture with "just a title, organize later" (concept §17) - it already has a dedicated,
 * richer entry point (manual Session logging from an Activity/Habit's own Detail screen,
 * DEV-009), so routing Quick Add's thin picker into it would need real fields (which Activity,
 * date, duration) this sheet deliberately doesn't ask for. Note/Idea has no backing entity in
 * `/DATA_MODEL.md` at all yet - nothing exists for this picker to route into. §36's own
 * context-aware "+ suggests Add Boxing Session" behavior, and §37's Natural Language Quick Add,
 * are both later enhancements layered onto this same global entry point, not this pass's job.
 *
 * `ROUTINE` and `PROGRAMME` were both added to this enum later (an FB-W-era drift from §36's own
 * list, which never named them). `PROGRAMME` was removed per the product owner's manual-testing
 * feedback, because it genuinely has its own dedicated entry point: the Goals hub's Programmes
 * list wires an `onCreate` straight to `ROUTE_PROGRAMME_CREATE`. `ROUTINE` was removed in the
 * same pass on the same reasoning, but that reasoning was checked against the code and turned out
 * to be wrong for Routine specifically: `RoutineNavGraph.kt`'s `ROUTE_ROUTINE_CREATE` is never
 * navigated to from anywhere else in the app - Today/Plan only render a Routine's rows once one
 * already exists. Removing Quick Add's Routine entry made creating a new Routine completely
 * unreachable (caught by `.github/scripts/check-offline-launch.sh`'s smoke test, not by review).
 * `ROUTINE` is restored here until Routine gets its own dedicated creation entry point the way
 * Programme has one; only then should it be removed from Quick Add again.
 */
enum class QuickAddType {
    TASK,
    GOAL,
    ACTIVITY,
    HABIT,
    PROJECT,
    ROUTINE,
}
