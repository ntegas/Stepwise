package com.stepwise.feature.quickadd

/**
 * Deliberately `TASK`/`GOAL` only - `.github/scripts/check-offline-launch.sh` device-verifies
 * that Activity/Habit/Project/Routine/"More" are all ABSENT from this sheet
 * (`assert_label_absent Routine` etc.), so this narrowing is Codex's own tested intent, not an
 * oversight - and matches the owner's 2026-12-15 protocol (`ADR-030-unified-action-editor.md`):
 * exactly two choices here, nothing technical-entity-shaped.
 *
 * Routine's only remaining creation path is still a detour through the Task/Action form's
 * "Different days for each step" button (`TaskWeekdaysPicker.canStartStepSchedule`) - this
 * project's own review panel had flagged that detour as a discoverability/data-loss regression
 * awaiting an owner decision. The owner's 2026-12-15 protocol §4 ("a simple action must be
 * upgradable to steps/repeat in place, without creating a new object or losing data") resolves
 * the data-loss half of it: steps already typed on the Task form now carry over as the new
 * Routine's initial steps instead of being discarded (`ERROR_REGISTER.md`). The discoverability
 * half (it is still a navigation to a visually distinct screen, not an in-place expansion of the
 * same one) remains open for a later FIX-01/02 pass.
 */
enum class QuickAddType {
    TASK,
    GOAL,
}
