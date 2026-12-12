package com.stepwise.feature.quickadd

/**
 * Deliberately `TASK`/`GOAL` only - `.github/scripts/check-offline-launch.sh` device-verifies
 * that Activity/Habit/Project/Routine/"More" are all ABSENT from this sheet
 * (`assert_label_absent Routine` etc.), so this narrowing is Codex's own tested intent, not an
 * oversight. This project's own internal review panel independently found that Routine's only
 * remaining creation path (a detour through a blank Task/Action form's "Different days for each
 * step" button) is a real discoverability regression - see `/PROJECT_STATE.md`'s review entry for
 * this batch. That conflict between two AI agents' work on this same branch is flagged there for
 * the owner to resolve, not silently picked one way or the other here - this enum, and the device
 * test it must match, stay as Codex left them until that's decided.
 */
enum class QuickAddType {
    TASK,
    GOAL,
}
