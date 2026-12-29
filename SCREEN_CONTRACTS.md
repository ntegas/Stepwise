# SCREEN_CONTRACTS.md — What must be on each screen (FIX-00)

Extracted from `docs/design/DESIGN_HANDOFF.md` §4 ("Screens → existing code → change") as a checklist contract: the elements a screen must contain to be considered design-complete, independent of the exact visual treatment. `DESIGN_HANDOFF.md` §4 stays the source for the full per-screen change description and existing-code mapping; this file does not repeat that column, only the checkable invariants derived from it. Track per-screen status in `DESIGN_PARITY.md`, not here.

| Screen | Must contain |
|---|---|
| Today | focus card linking to a Goal; search icon; "Входящие N" + "Итоги недели" chips; overdue section with Сделал/Перенести; each row: ✓ · title (→ Activity) · ▶ timer · ⋯ sheet; cascade toast after ✓ |
| Timer | full-screen presentation; Stop control that saves exactly one Session |
| QuickAdd | **superseded**: the two-choice Действие/Цель entry defined in `ADR-030-unified-action-editor.md` replaces this contract until the owner resolves §7#4 fully |
| Inbox | inline capture field; "Назначить" action per item |
| Search | type filter chips; reachable from every tab |
| Goals | segment control Цели/Сферы жизни; status badge (Ahead/On track/Behind/Paused) per goal row; library tiles (Дела, Привычки, Проекты) |
| GoalDetail | progress hero; Pace & Forecast card; weekly bars; linked Activities/Habits; optional Milestones; History link; Pause/Archive controls; "Начать" CTA |
| GoalForm | **superseded**: creation absorbed into the Unified Action Editor per ADR-030 |
| LifePlan | vision card; month attention bar; per-area Attention/Execution/Trend |
| Vision | whole-life vision field; per-area vision fields |
| Projects | each row shows its linked goal + progress |
| Habits | ✓ per row; 7-day dot strip; partial state supported |
| Activities | lifetime totals per activity |
| Activity (detail) | Timer / Add-session controls; period stats; linked goals; recent sessions list |
| Plan | День/Неделя/Месяц/Год segment; week strip; reschedule sheet (this-occurrence-only copy); month grid; year bars |
| Progress | period segment; execution hero; status bar (Done/Partial/Missed/Rescheduled); areas → activities drill-down; observation card; link to Personal History |
| LifeArea | 4 independent metrics; goals list; activities list |
| History | each row opens an edit-session sheet with a live recompute notice before save; delete control |
| WeeklyReview | auto-generated summary; Apply / Edit / Ignore controls per recommendation |
| PersonalHistory | yearly totals; derived skills shown passively (no RPG mechanics — canon guardrail) |
| Settings | grouped list; "Моя жизнь" section |
| TabBar | 4 tabs (Сегодня, Цели, План, Прогресс) + global ＋ control present on all of them |

For the navigation edges between these screens, see `DESIGN_HANDOFF.md` §5 — not duplicated here since it changes independently of each screen's own contents.
