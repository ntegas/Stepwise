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
 */
enum class QuickAddType {
    TASK,
    GOAL,
    ACTIVITY,
    HABIT,
    PROJECT,
    ROUTINE,
    PROGRAMME,
}
