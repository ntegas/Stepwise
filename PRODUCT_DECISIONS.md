# PRODUCT_DECISIONS.md — Index of owner decisions (FIX-00)

This file is an **index with links**, not a restatement. Full architecture decisions already live in `/ADR/` (one file per decision, with context/alternatives/consequences/reversibility); the full historical narrative of how and why each was reached lives in `/DEVELOPMENT_LOG.md`. Per the owner's own 2026-12-15 instruction ("дополнить, а не дублировать"), this file exists only to give a single place to scan *what was decided*, each entry pointing to its ADR and/or log entry for the actual reasoning — never copy that reasoning here, or the two will drift.

| Decision | Date | Record |
|---|---|---|
| Native Android platform | — | `ADR/ADR-001-native-android-platform.md` |
| Supabase backend, offline-first, Session as canonical execution fact | — | `ADR/ADR-002` … `ADR-006` |
| Goal `progressMode` enum (METRIC/TARGET_VALUE/FREQUENCY/MILESTONES/TASKS/MANUAL), additive/reversible | — | `ADR/ADR-007-goal-progress-mode.md` |
| `dev` build flavor repurposed as the local offline build | — | `ADR/ADR-022-dev-flavor-repurposed-as-stepwise-local-offline-build.md` |
| Routine/Programme composition, reschedule, and duration/Timer-lifetime rules | — | `ADR/ADR-023`, `ADR-024`, `ADR-025` |
| Local action steps; weekly action schedules | — | `ADR/ADR-026-local-action-steps.md`, `ADR/ADR-027-weekly-action-schedules.md` |
| Functional Beta sequencing override: usable local Android beta before DEV-034 | 2026-12-04 | `ROADMAP.md` §"Functional Beta — owner-approved sequencing override"; `DEVELOPMENT_LOG.md` |
| Security work moves last, after design and the app itself are finished (existing DEV-007–030 controls unaffected) | 2026-12-06 | `ROADMAP.md` same section; `DEVELOPMENT_LOG.md` |
| Apple-HIG UI redesign proposal (FB-D) commissioned; `DESIGN_HANDOFF.md` is a proposal, not canon, until approved per-item | 2026-12-11 | `docs/design/DESIGN_HANDOFF.md` §7 (open conflicts), `ROADMAP.md` §"FB-D" |
| Session retrospective: 6 new standing process rules (ANTI_ERROR_STANDARD.md §19) | 2026-12-14/15 | `DEVELOPMENT_LOG.md`, "Owner-requested retrospective" |
| **Unified Action Editor** replaces separate Task/Activity/Habit/Project creation screens ("Вариант 1 — один редактор") | 2026-12-15 | `ADR/ADR-030-unified-action-editor.md`; `DEVELOPMENT_LOG.md`, "Owner product-correction review" |
| Fact-only goal tracking reuses existing `GoalProgressMode.MANUAL`, no new enum value ("Вариант 1 — переиспользовать MANUAL") | 2026-12-15 | `DEVELOPMENT_LOG.md` same entry; mechanism already documented in `ADR/ADR-007-goal-progress-mode.md` |
| FIX-00–15 product-correction sequence adopted as the current work order | 2026-12-15 | `ROADMAP.md` §"FIX-00–15"; `DEVELOPMENT_LOG.md` same entry |
| Variant-C cycle scheduling (day-sequence with reusable, copyable day templates) built as a UI/grouping layer over existing `EveryNDays`+`startsOn`, no new schema; `DATA_MODEL.md` §78/§79 corrected (Composition schema is deployed, not a design gate - an earlier log entry's claim otherwise was wrong) | 2026-12-15 | `DEVELOPMENT_LOG.md`, "FIX-01–06 implementation batch" |

Add a row here the same time a decision is recorded in an ADR or in `DEVELOPMENT_LOG.md` — never instead of one of those.
