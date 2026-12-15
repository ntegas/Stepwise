# DESIGN_PARITY.md — Per-screen design-parity status (FIX-00)

Tracks, per mockup screen, whether the real Android screen matches `docs/design/ui/*.dc.html` and whether any `DESIGN_HANDOFF.md` §7 conflict blocking it has been resolved. This file does not restate `DESIGN_HANDOFF.md` §4's "existing code / key changes" table — see that table for what each screen still needs; this file only tracks status and picks up from §7 once a conflict is resolved. Verify parity with real Android screenshots in light/dark, ru/en, narrow/wide, large-text, long-titles, open-keyboard, empty and full-list states before marking a screen "Parity confirmed" — a visual read of the mockup alone is not enough.

Status values: **Not started** / **In progress** / **Parity confirmed** / **Blocked on conflict**.

| Mockup screen | Status | Note |
|---|---|---|
| Auth | Not started | restyle only, per §4 |
| Today | Not started | depends on Unified Action Editor (FIX-01) for the ✓/⋯ row behavior |
| Timer | Not started | |
| QuickAdd | Blocked on conflict → now partially resolved | §7#4's natural-language parser is superseded by the owner's simpler two-choice (Действие/Цель) + Unified Action Editor flow (ADR-030); confirm with owner before implementing either version |
| Inbox | Not started | |
| Search | Not started | |
| Goals | Blocked on conflict → now resolved | §7#1 (global ＋ hidden on Goals) is resolved by the owner's protocol: the global ＋ is meant to appear on all 4 tabs; `QUICK_ADD_FAB_ROUTES` needs updating when FIX-01 lands |
| GoalDetail | Not started | |
| GoalForm | Superseded | absorbed into the Unified Action Editor per ADR-030; this mockup screen no longer has a separate implementation target |
| LifePlan | Not started | |
| Vision | Not started | |
| Projects | Not started | creation path absorbed into Unified Action Editor per ADR-030; the list/detail screen itself is unaffected |
| Habits | Not started | creation path absorbed into Unified Action Editor per ADR-030; `HabitDetailScreen` itself is unaffected |
| Activities | Not started | |
| Activity | Not started | creation path absorbed into Unified Action Editor per ADR-030; `ActivityDetailScreen` (Timer/stats/history) itself is unaffected |
| Plan | Not started | |
| Progress | Not started | |
| LifeArea | Not started | |
| History | Not started | |
| WeeklyReview | Blocked on conflict | §7#5 sequencing against ROADMAP.md still open |
| PersonalHistory | Blocked on conflict | §7#5 sequencing against ROADMAP.md still open |
| Settings | Not started | |
| TabBar | Blocked on conflict | §7#2 (floating capsule vs. standard bottom nav) still open |
| Main | N/A | analysis board, not a shipped screen |

Still-open `DESIGN_HANDOFF.md` §7 conflicts not superseded by the owner's 2026-12-15 protocol: #2 (tab bar form), #5 (Weekly Review/Personal History/Skills sequencing), #6 (theme/dark mode). #7 (illustrative numbers) was never a real conflict.
