# BUTTON_BEHAVIOR.md — Expected tap result per interactive element (FIX-00)

Extracted and expanded from `docs/design/DESIGN_HANDOFF.md` §6 ("Interactions worth copying exactly") and the button/control mentions scattered through its §4 screen table, so both live in one place instead of drifting apart. `DESIGN_HANDOFF.md` stays the source for screen-level visual change; this file is the source for "what happens when you tap this," checked against `REGRESSION_MATRIX.md` after any change to the control it describes.

## Global

- **＋ (global add)**: per the owner's 2026-12-15 protocol (superseding `DESIGN_HANDOFF.md` §7#1's "hidden on Goals" conflict), appears on all 4 primary tabs and opens exactly two choices: Действие / Цель — not a technical-entity picker (Task/Habit/Activity/...). See `ADR-030-unified-action-editor.md`.
- **✓ (mark complete)**: toggles the unified three-state mark; shows the cascade toast ("«Бокс» ✓ · +1 ч → цель 73/100 ч · прогноз и баланс обновлены"); double-tapping must never double-count — idempotent per `PRODUCT_CANON.md` §60. The mark must always be correctable afterward (tap again to move to Partial, then back to not-done) — never locked once set.
- **⋯ (row overflow sheet)**: opens Частично / Перенести / Пропустить / Открыть дело. "Частично" for a duration-tracked action (e.g. 40 of 60 min) counts as +40 min, never 0.
- **▶ (inline timer)**: opens the full-screen Timer; Stop saves a Session and is idempotent (cannot create two Sessions from one Stop tap).
- **Overdue row's "Сделал" / "Перенести"**: "Сделал" records completion against the original date, not today; "Перенести" opens the reschedule sheet (see below). Overdue items never auto-roll onto Today on their own — per `PRODUCT_CANON.md` §18, a tap is always required.

## Reschedule

- Reschedule sheet confirms, in its own copy: "Переносится только это занятие — расписание серии не меняется." Rescheduling one occurrence must never silently change the recurring schedule itself.

## Goal/Activity detail

- **"Начать" CTA** (GoalDetail): starts the linked Activity/first action toward that goal — does not itself mark anything complete.
- **Pause / Archive** (GoalDetail): Pause keeps the goal visible but excluded from active-progress calculations; Archive removes it from default lists without deleting history.
- **Edit session (History row tap)**: opens an edit-session sheet that shows, before saving, exactly which totals will be recomputed (goal, week/month/year, pace, forecast, balance — `PRODUCT_CANON.md` §61) — the recompute notice must appear before save, not after.

## Settings

- Every settings toggle must change real, observable app behavior the moment it's flipped — not just persist a preference value with no effect (see `USER_SCENARIOS.md` SC-009, `REGRESSION_MATRIX.md`).
