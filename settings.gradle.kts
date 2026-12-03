pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "stepwise-android"

// Module set stays minimal on purpose. ARCHITECTURE.md §5 defines the full target
// module graph (:app, :core:calculation, :domain, :core:network, :core:sync,
// :data, :core:notifications, :feature:*) — each is added only by the DEV task
// that actually populates it with real code, per ROADMAP.md's "do not create
// speculative infrastructure." :core:common (DEV-001), :core:designsystem
// (DEV-003), :core:model (DEV-004), :core:database (DEV-005), :domain and :data
// (DEV-006), :core:network (DEV-007) exist because those tasks build real content
// into them now.
include(":core:common")
include(":core:designsystem")
include(":core:model")
include(":core:database")
include(":domain")
include(":data")
include(":core:network")
include(":core:sync")
// DEV-015 populates both of these with real code (the first UI task) - :app is the
// composition root (Hilt DI graph, Navigation, MainActivity); :feature:today is the
// first :feature:* module, depending only on :domain/:core:model/:core:designsystem/
// :core:common per ARCHITECTURE.md §5, never :core:database/:core:network/:data directly.
include(":app")
include(":feature:today")
// `/ARCHITECTURE.md` §5 already names `:feature:onboarding-auth` in the canonical module graph
// (DEV-015 review, architecture reviewer, MEDIUM: an earlier draft built Sign In directly inside
// `:app` instead, routing around an already-decided module placement rather than surfacing a
// genuine conflict - there wasn't one, the doc already answered this, so fixed to match it).
include(":feature:onboarding-auth")
// DEV-016: the second real :feature:* module (Goals list/detail/create-edit, Milestones) -
// same module-boundary rule as :feature:today/:feature:onboarding-auth.
include(":feature:goals")
// DEV-017: the third real :feature:* module (Plan/Calendar) - same module-boundary rule.
include(":feature:plan")
// DEV-018: the fourth real :feature:* module (Activities/Habits) - same module-boundary rule.
include(":feature:activities")
// DEV-021: the fifth real :feature:* module (Vision/Life Areas/Life Plan — ARCHITECTURE.md's
// module table already named it, shared with DEV-022's Life Balance) - same boundary rule.
include(":feature:vision")
// DEV-024: the sixth real :feature:* module (Progress tab, History, Session History drill-down —
// ARCHITECTURE.md's module table already named `:feature:progress`) - same boundary rule.
include(":feature:progress")
// DEV-019: the Calculation Engine (Goal Progress/Execution Rate/Activity stats) - pure Kotlin,
// depends only on :core:model/:core:common, per ARCHITECTURE.md §5's own module table.
include(":core:calculation")
// DEV-025: the seventh/eighth/ninth real :feature:* modules - Task Create/Edit + Inbox,
// cross-entity Search, and the global Quick Add entry point. ARCHITECTURE.md §5's own module
// table already named all three (":feature:tasks-inbox, :feature:search, ... :feature:quickadd")
// as their own modules rather than duplicated per-feature, since both Search and Quick Add are
// genuinely cross-cutting concerns that touch every other entity. Same module-boundary rule.
include(":feature:tasks-inbox")
include(":feature:search")
include(":feature:quickadd")
// DEV-027: the domain-owned ReminderScheduler interface's sole implementation
// (ARCHITECTURE.md §18/ADR-019) - AlarmManager/WorkManager/notification channels live here,
// contained to one module so Android/Play policy churn never touches :domain or any feature
// module. ARCHITECTURE.md §5's own module table already named it.
include(":core:notifications")
// DEV-028: the Android Home Screen Widget (ARCHITECTURE.md §19) - a Jetpack Glance presentation
// layer with zero dependency on :core:database/:core:network/:data (§19.2/§27's own isolation
// rule, AC10), so a second execution path for Done/Timer is a compile-time impossibility, not
// just a code-review convention. ARCHITECTURE.md §5's own module table already named it.
include(":feature:widget")
// DEV-030: Settings/Account/Export/Delete (`ADR-021`) - same module-boundary rule as every other
// :feature:* module (:domain/:core:model/:core:designsystem/:core:common only).
include(":feature:settings")
