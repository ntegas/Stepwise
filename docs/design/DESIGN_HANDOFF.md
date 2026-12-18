# DESIGN_HANDOFF.md — UI redesign handoff (Apple-HIG-style)

Status: **proposal, not canon.** Nothing here is binding until the product owner approves it (see `/ANTI_ERROR_STANDARD.md` §4 and `/PRODUCT_CANON.md` concept-change process). Items that conflict with decided architecture/UX are isolated in §7.

Source of truth for pixels: `docs/design/ui/*.dc.html` (23 screens + the shared `TabBar` component; 390×844, Russian copy). They are HTML mockups of a design tool (`<x-dc>`, `{{holes}}`, `<sc-for>`); read them for layout, copy and links, **do not ship them**. Live copy: https://claude.ai/artifact/VwASRhq1dfCmrQjj4UdDNX

Target implementation: Jetpack Compose in `:core:designsystem` (tokens/components) and the `:feature:*` modules. Follow `/DEVELOPMENT_PROTOCOL.md` (centralization, no hardcoded strings — i18n ru/en, no raw dp/color literals in feature code).

## 1. Principles
1. Powerful underneath, simple every day: ~80% of use is Look → Do → Mark. One tap on ✓ completes; everything else is derived (Session → Activity → Goal → Life Area → Week/Month/Year → Pace → Forecast → Life Balance).
2. Every daily action reachable in ≤2 taps. Depth (history, edit session) may be 3–4.
3. Progressive disclosure: forms show name/target/deadline; the rest sits under "More options".
4. Show data, not verdicts. Life Area shows Attention / Execution / Goal progress / Trend separately (canon §8, §63).
5. Colour carries meaning: blue = action, green = progress/ahead, orange = partial, red = risk/overdue.

## 2. Tokens (proposal; map to `StepwiseTheme`)
| Token | Value | Notes |
|---|---|---|
| accent | `#0B63E5` | primary action, selected tab |
| background (grouped) | `#F2F2F7` | screen bg |
| surface | `#FFFFFF` | cards |
| label | `#111114` | primary text |
| label secondary | `#6A6A70` | ≥4.5:1 on both bgs |
| separator | `#EBEBF0` | list dividers |
| success / ahead | `#197A32` | |
| partial | `#E08A00` | ring/fill only, not small text |
| danger / behind | `#B3261E` | |
| Life Area colours | Health `#197A32`, Finance `#B25000`, Career `#0B63E5`, Development `#8944AB`, Relationships `#D30F45`, Lifestyle `#007F8A` | user-configurable areas should store a colour/icon |
| Type | Inter in mockups (system font on device). Large title 34/700, title 20/700, body 17/400–600, caption 13, section header 13/600 uppercase | use `sp` |
| Radius | card 20, pill/segment 14, sheet 28–34, button 26–27 (height 52–54) | |
| Touch target | ≥44dp | |
| Motion | check ring fill .2s, progress bar .4s, toast 3.6s auto-dismiss | use `StepwiseMotion` |

## 3. Shared components to add/extend in `:core:designsystem`
- `StepwiseFloatingTabBar` — 4 tabs (Сегодня, Цели, План, Прогресс) in a capsule + round ＋ button beside it (replaces `StepwiseBottomNavigation` + FAB; ＋ shows on all tabs).
- `StepwiseLargeTitleHeader` (large title + optional round icon buttons: search, avatar).
- `StepwiseGroupedList` / `StepwiseListRow` (rounded card, dividers inset, chevron, trailing value).
- `StepwiseSegmentedControl` (Цели/Сферы жизни; Неделя/Месяц/Год/Всё время; День/Неделя/Месяц/Год).
- `StepwiseBottomSheet` (action sheet, reschedule, edit session, quick add).
- `StepwiseCheckCircle` (idle / done / partial states, 44dp hit area), `StepwiseProgressBar`, `StepwiseStatusPill`, `StepwiseToast` (cascade toast).
- Real `Switch`/`Checkbox` is still missing (see `DESIGN_SYSTEM.md`).
Domain rows (`GoalCard`, `TaskRow`, `ActivityRow`) stay in feature modules built on these.

## 4. Screens → existing code → change
Routes from `app/.../navigation/StepwiseNavHost.kt`. "NEW" = no screen exists yet.

| Mockup | Existing | Key changes |
|---|---|---|
| `Auth` | `SignInScreen` | restyle only |
| `Today` | `TodayScreen` | focus card → goal; avatar→Settings; search icon; chips "Входящие N" + "Итоги недели"; overdue actions (Сделал/Перенести); row = ✓ · title→Activity · ▶ timer · ⋯ sheet (Частично/Перенести/Пропустить/Открыть дело); cascade toast after ✓ |
| `Timer` | timer in Activity detail | full-screen timer; Stop saves Session (idempotent) |
| `QuickAdd` | `QuickAddType` sheet | text field with natural-language parse + confirm chips; manual type grid (Задача, Цель, Сессия, Привычка, Дело, Проект); context-aware inside an Activity (canon §36–37) |
| `Inbox` | `TaskInboxScreen` | inline capture field; "Назначить" |
| `Search` | `SearchScreen` | type filter chips; reachable from every tab |
| `Goals` | `GoalsListScreen` | segment Цели/Сферы жизни; library tiles (Дела, Привычки, Проекты) replace the "Manage" button stack; status badge Ahead/On track/Behind/Paused |
| `GoalDetail` | `GoalDetailScreen` | big progress, Pace & Forecast card, weekly bars, linked Activities/Habits, optional Milestones, History link, Pause/Archive, "Начать" CTA |
| `GoalForm` | `GoalFormScreen` | name/target/unit/deadline with a date picker (no `YYYY-MM-DD` text); "Ещё параметры" disclosure |
| `LifePlan` | `LifePlanOverviewScreen` | vision card, attention bar for the month, areas with Attention/Execution/Trend |
| `Vision` | `VisionFormScreen` | whole-life + per-area vision |
| `Projects` | `ProjectListScreen` | rows with goal + progress |
| `Habits` | `HabitsListScreen` | ✓ per row, 7-day dots, partial supported |
| `Activities` | `ActivitiesListScreen` | lifetime totals |
| `Activity` | `ActivityDetailScreen` | Timer / Add session buttons, period stats, linked goals, recent sessions |
| `Plan` | `PlanScreen` | День/Неделя/Месяц/Год; week strip; reschedule sheet (this occurrence only); month grid; year bars |
| `Progress` | `ProgressScreen` | period segment; execution hero; status bar (Done/Partial/Missed/Rescheduled); areas → activities drill-down; observation card; link to Personal history |
| `LifeArea` | partly in `LifePlan` | 4 independent metrics, goals, activities |
| `History` | `HistoryScreen` | tap row → edit-session sheet with live recompute notice; delete |
| `WeeklyReview` | NEW | auto summary + Apply / Edit / Ignore recommendation |
| `PersonalHistory` | NEW | yearly totals, derived skills (passive; no RPG mechanics — canon guardrail) |
| `Settings` | `SettingsScreen` | grouped list; adds "Моя жизнь" rows |
| `TabBar` | `StepwiseBottomNavigation` | shared component |
| `Main` | — | analysis board (findings, nav map, tap table) |

## 5. Navigation map
Tabs: Today · Goals · Plan · Progress; ＋ everywhere → QuickAdd.
- Today → Activity, Timer, GoalDetail, Inbox, WeeklyReview, Search, Settings, Plan (reschedule)
- Goals ⇄ LifePlan (segment); Goals → GoalDetail, GoalForm, Activities, Habits, Projects, Search
- GoalDetail → GoalForm, Activity, Habits, History, LifeArea, Timer
- LifePlan → LifeArea, Vision, Settings
- Plan → Activity; Progress → LifeArea → Activity → History; Progress → WeeklyReview, PersonalHistory
- Activity → Timer, History, GoalDetail, GoalForm
- Settings → Vision, LifePlan, Auth (sign out)
Open every `<a href="...">` in `ui/*.dc.html` for the exact link set.

## 6. Interactions worth copying exactly
- ✓ toggles and shows toast "«Бокс» ✓ · +1 ч → цель 73/100 ч · прогноз и баланс обновлены"; double tap must not double-count (idempotent, canon §60).
- Partial: 40 of 60 min counts as +40 min, never 0.
- Reschedule copy: "Переносится только это занятие — расписание серии не меняется."
- Edit session: changing 60→40 min shows which totals will be recomputed; save recomputes goal, week/month/year, pace, forecast, balance (canon §61).
- Overdue does not auto-roll to Today (canon §18).

## 7. Conflicts / decisions needed (do NOT implement silently)
1. **Global ＋ on the Goals tab.** Code deliberately hides the FAB on Goals (DEV-025 user-flow review, `QUICK_ADD_FAB_ROUTES`). Design shows ＋ everywhere with "new goal" in the header.
2. **Tab bar form** — floating capsule + round ＋ instead of standard bottom navigation + FAB.
3. **Library tiles on Goals** replace the "Manage" row; Inbox/Search move to Today chip / header icons.
4. **Natural-language quick add** is canon §37 but not yet implemented; needs a parser design (new cross-cutting piece, ANTI_ERROR §5).
5. **Weekly Review, Personal History, derived Skills** are canon (§52–53, §51) but unbuilt; confirm sequencing against `/ROADMAP.md`.
6. **Theme/colours** replace the provisional palette in `DESIGN_SYSTEM.md`; dark theme not designed yet.
7. Mockup numbers (73/100 h, forecast 17 Dec, etc.) are illustrative, taken from canon examples.

For each approved item, run the consistency audit and affected-consumer inventory from `/ANTI_ERROR_STANDARD.md` and update every doc that states the old decision.

## 8. Suggested implementation order
1. Tokens + shared components (§3). 2. Today. 3. Goals/GoalDetail/GoalForm. 4. Plan/Progress. 5. Activity/History/Timer. 6. QuickAdd. 7. Remaining + new screens. Use accelerated batches per ANTI_ERROR_STANDARD.md §18. Compare each screen with its HTML and navigation in §5 before the integrated Android run.
