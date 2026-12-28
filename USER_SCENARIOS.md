# USER_SCENARIOS.md — Cross-cutting user journeys (FIX-00)

This file holds end-to-end user scenarios that cut across screens and features — the thing a real person actually does, not a per-task checklist. `/docs/dev-plan-detailed.md` already carries per-DEV-task prompt/expected-result/verification detail; this file does not duplicate it and should link to the relevant DEV/FIX task instead of restating its steps. Added per the owner's 2026-12-15 product-correction protocol (see `DEVELOPMENT_LOG.md`, "Owner product-correction review").

Every scenario below must be checked with the 12-level verification chain (user action → Compose UI → event handling → ViewModel/state → UseCase → business rules → Repository → DAO → database → re-read → dependent-screen updates → persistence after restart) before it is marked verified — passing CI or touching one screen is not sufficient. Record actual verification evidence (device, build, date) in `PROJECT_STATE.md` against the owning FIX/DEV task, using the status vocabulary defined there, not here.

## SC-001 — Simple action, no extras
Create an action with only a name, nothing else. It must be creatable in ≤2 taps from the global `＋`, appear wherever a plain action belongs (Today if dated today, Inbox otherwise), and be completable with one tap. No step/repeat/goal fields should be required or visible unless the user opens "Дополнительные параметры."

## SC-002 — Action upgraded to steps + a specific weekday repeat
Start from SC-001's simple action, then add steps and a repeat limited to specific weekdays (e.g. Mon/Wed), without creating a new object or losing the original name/history. Confirm it now appears only on the scheduled weekdays, independently markable per day.

## SC-003 — Workout with different exercises per weekday
Create a routine where each weekday has a different step sequence (variant B: per-weekday steps) and, separately, one with day templates reused across weeks (variant C: day-sequence/cycle, e.g. "Monday — Chest" reused). Confirm both variants are reachable from the same editor, not two different screens.

## SC-004 — Status-correction sequence stays consistent everywhere
Mark an action done, then correct it to partial, then back to not-done, using the unified ○→🟢→🟠→○ mark. Confirm the same state is reflected, with no duplicate completion records, across Today, Plan, Lists, Progress and History at every step.

## SC-005 — Life Area → Goal → Action chain
Create a Life Area, a Goal under it, and an Action linked to that Goal, confirming none of the three is mandatory for the others to exist (an Action can exist with no Goal; a Goal can exist with no Life Area) and that completing the Action updates the Goal's and Life Area's progress without a manual step.

## SC-006 — A 5-item list with mixed state
Create a list (Apple-Reminders-style, not "action with steps" — see FIX-11) of 5 items with mixed due dates, one partially done, one moved to another date. Confirm list semantics stay distinct from a stepped action's semantics throughout.

## SC-007 — Multiple goal-tracking modes on real goals
Create one goal of each supported tracking mode (metric, count, time, value, milestone, and fact-only/MANUAL per the owner's "Вариант 1 — переиспользовать MANUAL" decision) without forcing a numeric field on the fact-only case. Confirm Progress renders each correctly.

## SC-008 — Data survives restart and an in-place update
Create data covering SC-001–007, force-stop the app, relaunch, and separately simulate an in-place app update. Confirm nothing is lost or duplicated either way.

## SC-009 — Settings toggles verified by actual behavior change
For each user-facing settings toggle, confirm flipping it changes real app behavior, not just a stored preference value with no observable effect.

## SC-010 — Time-boundary cases
Using controlled test data/time (never the owner's real phone clock): today/tomorrow boundary, week-end, month-end, year-end, a timezone change, a DST transition, and both past and future dates. Confirm scheduling, "today's agenda," and history all resolve correctly at each boundary.
