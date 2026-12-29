# ROADMAP.md — Stepwise Development Roadmap & Operating Process

This is the single authoritative implementation sequence for Stepwise: the DEV-000...DEV-037 task list, how work moves through it, and the process rules (commit discipline, branch safety, multi-agent coordination, product-owner interaction) that govern *sequencing*, as opposed to `/DEVELOPMENT_PROTOCOL.md`, which governs how code itself must be structured. `DEVELOPMENT_PROTOCOL.md` carries a canonical-reference pointer to this file rather than duplicating the roadmap.

**Superseded as the current work order by FIX-00–15 (owner-approved 2026-12-15, see the section near the end of this file).** The DEV-000...DEV-037 sequence, and the FB-W00-14/FB-D01-08/FB-P01-04 sequencing below, stay authoritative for everything they already cover and are not discarded — new work starts from FIX-00–15 until that sequence itself says otherwise.

Live position (current task, blockers, decisions made, verification debt) is tracked in `/PROJECT_STATE.md`, not here — this file defines the sequence and the rules of the road; `PROJECT_STATE.md` says where we currently are on it. Historical narrative of what happened at each stage goes in `/DEVELOPMENT_LOG.md`. The audit/change-management process itself (anti-duplication search, consistency audit, affected-consumer inventory, never-change-silently rule, retrospectives) is `/ANTI_ERROR_STANDARD.md` — this file assumes that process and does not restate it.

This document originates from the user's "Master Autonomous Development Plan," corrected by the explicit decisions in the round that also produced `/ANTI_ERROR_STANDARD.md` §0/§10 (see `/DEVELOPMENT_LOG.md`, Phase 1.8): canonical files stay root-level (not nested under `docs/`), and the roadmap lives here rather than inside `DEVELOPMENT_PROTOCOL.md`.

`/docs/dev-plan-detailed.md` carries a per-DEV-task elaboration (prompt, expected result, verification checklist) of the same DEV-000...DEV-037 sequence — a detail layer, not a competing source of truth. This file stays authoritative for sequence, checkpoints, and process; where the two disagree, this file and the actual repository state win, per that document's own stated relationship to it.

## Operating Mode

Work continuously through the approved DEV sequence below. For every DEV task, the cycle is:

```text
PREFLIGHT → IMPACT ANALYSIS → IMPLEMENTATION → TESTS → REGRESSION → DIFF REVIEW → DOCUMENTATION → COMMIT → NEXT TASK
```

The product owner does not need to manually approve routine implementation details already determined by canonical documentation. Proceeding automatically to the next DEV task is allowed when:

- acceptance criteria are satisfied;
- relevant tests pass;
- no unresolved architectural contradiction exists;
- no security blocker exists;
- no destructive migration/data-loss risk exists;
- no unresolved product-semantic decision is required.

Stop and request a decision when proceeding would require guessing about: product semantics; canonical data ownership; destructive data migration; security/trust boundaries; authorization; subscription/entitlement semantics; major architecture changes; irreversible behavior; or a contradiction between canonical specifications. Never silently choose an interpretation in these cases — surface it per `/ANTI_ERROR_STANDARD.md` §4.

## Environment & Verification Debt

This sandbox has JDK 21 and Gradle 8.14.3 but no Android SDK, and the official SDK distribution host (`dl.google.com`) is blocked by the outbound proxy's organization policy — confirmed by direct connection attempt and by the proxy's own status endpoint, not assumed. This was checked, not accepted as a default: an official-channel install was attempted first (per the product owner's explicit instruction to try before declaring a limitation), using no mirrors, no unofficial archives, no TLS bypass, and no unverified scripts. Recorded verbatim as required:

```text
ENVIRONMENT LIMITATION:
Android SDK unavailable in current Claude execution environment.
```

Consequences:

- Every Android-specific claim is labeled either `VERIFIED` or `NOT VERIFIED — ANDROID SDK REQUIRED` — never asserted as tested/working/passed without actual execution having occurred.
- `PROJECT_STATE.md` carries a **VERIFICATION DEBT** section, per DEV-task, listing exactly which Android-specific checks are outstanding, e.g.:
  ```text
  VERIFICATION DEBT

  DEV-003
  - Compose compilation — NOT VERIFIED

  DEV-005
  - Room Android integration tests — NOT VERIFIED
  ```
  A DEV task is not production-verified while a required Android-specific check for it remains `NOT VERIFIED`.
- **GitHub Actions is the authoritative independent Android verification environment**, built out starting DEV-001/DEV-002 using official/widely-trusted actions, pinned versions where appropriate. Minimally, as relevant code appears: Gradle build, Android compilation, unit tests, lint, static analysis — then later Room/migration tests, instrumentation tests where justified, security checks, and release build verification. Heavy CI jobs are added only when actually needed, not speculatively.
- Division of labor: this sandbox does implementation, pure-JVM tests (`:core:model`, `:core:calculation`, `:domain` — deliberately Android-SDK-free), and local static analysis; GitHub CI does Android SDK compilation and Android-specific checks.
- Development is not blocked entirely by the missing SDK — DEV tasks (and parts of DEV tasks) that can be correctly implemented and verified without it proceed. But a large volume of unverified Android-specific code must not accumulate; a working Android CI becomes a mandatory quality gate once an Android-heavy stage is reached.
- If the environment changes (SDK becomes installable, or CI comes online), this section and the VERIFICATION DEBT list in `PROJECT_STATE.md` are updated to close out debt as it's actually resolved — not preemptively.

## Functional Beta — owner-approved sequencing override (2026-12-04)

Before DEV-034, prioritize a usable local Android beta. DEV-034 is deferred, not passed; existing security controls remain mandatory. DEV-035 local regression work may proceed early. Cloud convergence, billing and public release remain outside this beta; DEV-034 and all applicable production gates must be completed before public release.

Work sequence:
- FB-01: Trace PRODUCT_CANON requirements to actual code, navigation and tests; classify missing, partial, implemented-unverified and verified.
- FB-02: Verify calculation and execution invariants, including edit/delete recomputation, recurrence, multi-metric and multi-goal sessions.
- FB-03: Verify cross-feature integration, local persistence and widget consistency.
- FB-04: Walk actual user flows, accessibility and navigation; identify missing or unusable controls.
- FB-05: Fix verified functional gaps in coherent, isolated changes, without reducing canonical scope.
- FB-06: Build a local APK and verify on a physical phone; record remaining device-only checks.
- Resume DEV-034 and remaining production gates after local beta validation.

Acceptance gate: the canonical daily loop works offline, survives restart, records one execution fact per action, and updates all linked progress without manual duplication. A green build alone is insufficient. Track evidence and unresolved gaps in PROJECT_STATE.md. No production security certification is implied.

**Owner sequencing instruction (2026-12-06): security work moves to dead last, after design AND the app itself are both finished, not merely after the local beta.** This extends the deferral above, not replaces it — DEV-034's own existing security controls (RLS, auth checks, ownership verification already shipped across DEV-007–030) stay in place and keep running in CI exactly as before; what's deferred is *starting the full audit pass and any further dedicated security-review work*, including the standing S3 independent-review gate restated at every checkpoint since DEV-007. The already-disclosed backstop is unchanged: DEV-034 and all applicable production gates must still be completed before public release - this instruction reorders when that work starts, not whether it happens.


### FB-R01 — Routines (owner-approved Functional Beta scope)

After FB-01 inventory, design composition against existing executable types and recurrence; implement as part of FB-05 before FB-06. Trace §§78,24,33,59–62. First reconcile ownership, grouping, historical membership and bulk-command atomicity with DATA_MODEL.md and ARCHITECTURE.md; then domain/persistence/migrations, Today/Plan expandable row and editor, analytics/history/widget regression, local APK. No second recurrence or execution engine. All Routine acceptance tests in ARCHITECTURE.md must pass before beta sign-off. Do not mark complete on documentation alone.

### Product backlog — personal development map and optional motivation (2026-12-04)

Owner direction: retain a Lifetime Progress map of accumulated practice time by activity/skill, accessible through Progress rather than adding daily-screen clutter. Timer and optional corrections belong in activity details/history; ordinary execution remains one-tap. Reuse existing duration, session, goal and milestone mechanisms; do not introduce a parallel counter. Exact navigation and duration attribution remain design decisions.

Deferred enhancement, not a Functional Beta acceptance gate: motivational milestones (e.g. 100/1,000/10,000 practice hours), visual journey, optional skill levels and achievements. Hours are effort, not proof of proficiency. No XP, ranking or reward economy approved. Revisit after core daily planning/execution is usable. This backlog entry does not authorize implementation or change existing runtime semantics.

## Functional Beta implementation work packages (2026-12-04)

This is the detailed coding sequence for the existing FB-01–06 / FB-R01 / FB-P01–04 roadmap, not a second roadmap. No existing DEV closure is revoked. Each package has one implementation owner, a small reviewable diff and recorded evidence. Before coding read ANTI_ERROR_STANDARD.md in full, DEVELOPMENT_PROTOCOL.md, relevant canon/ADR/security docs, current source and tests; reconcile PR #3 with current base, record branch and CI baseline. Continue independent work when a semantic gate blocks only one package.

| Package | Dependency / implementation scope | Exit evidence |
|---|---|---|
| FB-W00 | Reconcile branches, inspect current CI and full source tree; assign owner per package | Baseline SHA, actual CI run, no overlapping edits |
| FB-W01 | FB-01–04: trace all canon sections to source/routes/tests; inspect GetTodayAgendaUseCase, GetPlanRangeUseCase, ResolveOccurrencesUseCase, CompleteOccurrenceUseCase, GoalProgressCalculator, history and widget. Reproduce verified gaps; prioritize daily loop | Evidence matrix, affected consumers, test mapping; no speculative rewrite |
| FB-W02 | FB-05 foundation: fix independently verified existing execution/navigation/calculation defects in isolated changes. Descending target-value formula needs owner decision before changing approved semantics | Reproduction/regression tests, existing tests intact, CI |
| FB-W03 | FB-R01/P01 design checkpoint: compare composition alternatives against existing Activity/Task/Habit, schedule, occurrence and SessionIdentity. [ADR-023](ADR/ADR-023-routine-programme-composition.md) records the approved product rules and composition design | Architecture review, canonical/derived/local/sync classification, migration plan, R/P test mapping |
| FB-W04 | Shared model/persistence: extend core:model, core:database, domain and data only as justified by W03; repositories, mappers, transaction/outbox, indexes, migration, export/delete and sync compatibility | R-AC2/7, P1/2/12 (relevant layers), migration and restart evidence |
| FB-W05 | Shared domain: extend recurrence/occurrence resolution and canonical completion, bulk idempotency, standalone and on-demand execution, derived group status. No UI writes directly to Room | R-AC2–7/9, P1/2/4/5/12 (domain/integration evidence) |
| FB-W06 | Routine vertical slice: editor, ordered children and independent recurrence, expandable Today/Plan row, simple Done/Partial/Missed, no mandatory detailed input | R-AC1–4/10, P4/11; usable local flow |
| FB-W07 | Programme/library vertical slice: reusable activity, life-area grouping, dated/staged content for week/month/year, optional time/duration, on-demand access; reviewed import after format decision, validation/rollback | P1–4/11; programme editor and import evidence |
| FB-W08 | FB-P02: preview move-one versus shift remaining; preserve occurrence identity, rest days and history; no unrelated schedule shift. Decide period attribution and conflict semantics first | P7; schedule and notification regression |
| FB-W09 | FB-P02: period counts and drill-down, adherence versus actual effort versus goal progress; global history and edit/delete recomputation; no parent/child double-count | R-AC5/6, P5/6/10; cross-screen calculation parity |
| FB-W10 | FB-P03: optional duration/timer/correction via existing timer and session pipeline; decide provenance/default policy; lifetime map in secondary Progress, no gamification | P10/11, R-AC9; cumulative targets and correction regression |
| FB-W11 | FB-P03: extend existing Glance widget and notifications; same projection/commands, deep links, refresh and idempotency | R-AC8, P9; device widget verification |
| FB-W12 | FB-06 local APK checkpoint: clean install/upgrade, offline restart, full daily flow, migration, accessibility, localization, physical phone checks | All applicable R-AC1–10/P1–7/P9–12 evidence, CI and device results; calendar explicitly pending if not verified |
| FB-W13 | FB-P04 calendar design and implementation: provider choice, permissions, external identity, bidirectional schedule edits, loop suppression, conflict/deletion/revocation/timezone/retry, privacy. Existing security controls mandatory | P8; provider/device round-trip and permission tests; no completion inference |
| FB-W14 | Final integrated regression and retrospective; close verification debt only on evidence; resume DEV-034, remaining DEV-035–037 production gates | Full R/P matrix, CI, device evidence, security gates before public release |

W12 is a local APK milestone, not final sign-off of the expanded scope; W13 may be developed earlier once W08 is stable if environment and ownership permit. W14 requires calendar evidence or an explicit owner-approved deferral. No live Supabase project currently documented; local beta must not depend on cloud login. Detailed workout logging, AI import, gamification and new RPG state are not authorized work packages.

### FB-D — Apple-HIG UI redesign (owner-approved 2026-12-11)

Owner supplied a full design handoff (`/docs/design/DESIGN_HANDOFF.md` + `/docs/design/ui/*.dc.html`, 23 screens + tab bar) and approved it wholesale after a 5-reviewer alignment check against current code (see `PROJECT_STATE.md`'s "Design-alignment review" entry) - including its §7 conflicts (floating tab bar, always-visible context-aware ＋, library tiles replacing Goals' management row). Owner also approved building Weekly Review and Personal History/Skills (canonical per `PRODUCT_CANON.md` §53/§51, previously unbuilt) as part of this same effort, and approved starting implementation immediately on screens the still-open sub-decisions (NL quick add sequencing, theme/dark-mode finalization) don't block. Sequence follows `DESIGN_HANDOFF.md` §8's own order; each package follows the same per-package engineering contract below (preflight/implementation/verification/mechanical sweep/review/closeout) as the FB-W packages.

| Package | Scope | Exit evidence |
|---|---|---|
| FB-D01 | Tokens: colors (accent/background-surface split/status colors/life-area palette), shape radii, motion durations, per DESIGN_HANDOFF.md §2 | Updated `theme/Color.kt`/`Shape.kt`/`StepwiseMotion.kt`, CI green |
| FB-D02 | Shared components per §3: `StepwiseFloatingTabBar`, `StepwiseLargeTitleHeader`, `StepwiseGroupedList`/`StepwiseListRow`, `StepwiseSegmentedControl<T>`, `StepwiseBottomSheet`, `StepwiseCheckCircle`, `StepwiseStatusPill`, `StepwiseToast` (`StepwiseProgressBar` = existing `StepwiseLinearProgressIndicator`, gained a `color` param) | New files in `core/designsystem/.../component/`, CI green, none wired into a screen yet |
| FB-D03 | Today: floating tab bar wiring, focus card → goal, avatar→Settings, search icon, Входящие/Итоги-недели chips, overdue Сделал/Перенести, row ✓·title→Activity·▶timer·⋯sheet, cascade toast | R-AC/canon §18/§25 reachability fixes from the 5-reviewer findings; CI green |
| FB-D04 | Goals/GoalDetail/GoalForm: library tiles replace ManageRow, status badges, big progress + Pace&Forecast card wired to existing `GetGoalPaceForecastUseCase`, Target/Unit restored to primary fields (canon §12) | Goal screens show progress/pace/forecast the calculation engine already computes; CI green |
| FB-D05 | Plan/Progress: segmented control, week strip, month grid with per-day density, year bars, execution hero, status bar, areas→activities drill-down | CI green, Plan's disclosed "bare DatePicker" debt closed |
| FB-D06 | Activity/History/Timer: lifetime totals wired, full-screen timer, linked-Goal tap-through, edit-session sheet with recompute notice (canon §61) | CI green |
| FB-D07 | Quick Add: natural-language parse + confirm chips (canon §37, new parser - ANTI_ERROR §5 applies), context-aware inside an Activity | Parser design reviewed before merge; CI green |
| FB-D08 | Remaining screens (Inbox/Search/Settings/LifePlan/Vision/Projects/Habits/Activities/LifeArea/Auth) + two NEW screens (WeeklyReview, PersonalHistory with derived Skills - RPG-mechanics guardrail applies, canon §51) | Full screen set matches DESIGN_HANDOFF.md §4's table; CI + device evidence |

Not yet resolved at FB-D01/D02's start, tracked per DESIGN_HANDOFF.md §7 and re-visited as each blocks a specific package: theme/dark-mode finalization (§7.6, blocks nothing yet - dark theme untouched), NL quick-add parser design (§7.4, blocks only FB-D07).

### Per-package engineering contract

1. Preflight: fresh source/branch/ADR/test reads, anti-duplication search, requirements and consumer inventory; identify canonical data owner and unresolved semantics. Do not invent interfaces or physical tables in this plan.
2. Implementation: smallest coherent vertical change, existing design system and EN/RU strings, no parallel engines or stored derived totals, offline-first transactions, stable IDs, no destructive migration without approval.
3. Verification: map existing R-AC/P criteria to the named strategies in ARCHITECTURE.md (multiple packages may contribute evidence to one strategy; do not create duplicate tests just for the package). Add regression only for a stated criterion/finding/bug. Run relevant unit/integration/migration/UI tests and full applicable CI. No skipped/weakened tests; report actual results and SHA/run links.
4. Mechanical sweep: ANTI_ERROR_STANDARD §15 on every Kotlin change and review fix; 120-char lines, imports, OptIn, detekt function/method/return counts, lambda chains, exception types, sibling consistency. Verify real APIs/dependencies and JDK/Robolectric settings. Do not repeat known blocked SDK workarounds without evidence. Owner-agreed process note (2026-12-07, CI-round-trip cost observed on FB-W10's 4-iteration detekt chain): run this sweep locally before the first push so these findings are caught once, not per CI round-trip; if CI still surfaces more than one purely mechanical/style finding (detekt threshold, line length, import order — never a logic/test finding), fix and push them together in one follow-up commit rather than one push per finding. This applies only to mechanical findings, never to substantive logic — step 3's per-package verification (real tests, run before closeout) is unaffected and is not deferred to a later batch.
5. Review: existing roadmap review panel at required checkpoints, independent security review where required; resolve blockers, inspect full diff, no scope drift. Retrospective/process audit at checkpoints per §§10/16.
6. Closeout: update PROJECT_STATE with package owner, SHA, criteria/evidence, blockers and next package; DEVELOPMENT_LOG for meaningful changes/retrospectives; update canonical docs if approved decisions change. Commit coherently, no force push, no unapproved merge. Advance automatically only within approved semantics; continue independent packages if one is blocked. READY requires evidence, not a green build alone.

### Lists and daily planning — continuation after FB-W14

The owner approved making Lists the landing mode of the Tasks tab («Дела»), with Calendar as its second mode. See [the implementation, visual acceptance and prompts](docs/design/ACTION_LISTS_PLAN.md) for grouping, pinning and finding lists and scheduling their actions.

Implement the approved list walkthrough in the existing Android app. Keep the global menu at Action and Goal. A list contains independent actions, each with its own date and status. Steps belong to one action. Existing actions, sessions and checklist marks remain canonical.

| Step | Scope | Acceptance |
|---|---|---|
| Lists | Tasks opens Lists directly. Create, group, pin and find named lists. Add an action by entering a name. Reuse Project membership and the existing action editor. | An undated action survives restart. Giving it a date exposes the same action in Today and Calendar. Completing it from Today updates the list. |
| Schedule selected actions | Select unfinished, undated actions in a list and choose Today. Apply the dates in one local transaction. | The selected actions appear in Today with their existing steps and marks. The other actions and existing dates stay in place. |
| Month planning | Use a named list to collect monthly work. Add a Month view in Plan and open a day to see its scheduled actions. | Actions appear on their chosen days. Undated actions stay available in the named list. An action can be edited from either view. |
| Daily routine | Set a daily repeat for an action with steps through the existing routine and occurrence pipeline. | Each day has independent step marks. Finishing the last step completes that day. Earlier marks survive restart and schedule changes. The existing weekday-specific routine remains available. |
| Android review | Run the existing suite plus the new list, month and two-day routine scenarios. Check the flows on a physical Android when available. | Record exact PR head, CI link, APK and device evidence in PROJECT_STATE. Existing beta release gates retain their approved sequence. |

Use the existing editor to place a single checklist action in Today. Assigning independent items from a list to Today keeps them independent. The plan does not require automatic distribution across a month or conversion of existing tasks into copied steps.

For each screen in this walkthrough, write down the user's purpose, the first visible action, and where the result will appear. Use real Russian examples on Android. Check an empty list, a long title with large system text, entry with the keyboard open, and the result after Save and Back. Record observed usability issues alongside the functional test results. A person adding «Купить молоко» should be able to enter a name, save, and immediately find the action in the list they opened. Date, steps and repeat can be chosen when relevant.

## Development Roadmap

### DEV-000 — Repository & Architecture Preflight
Audit the actual repository: branches/current working state, Gradle structure, Android configuration, modules, package structure, dependencies, existing domain models, Room/database, repositories, Supabase/backend, navigation, Compose UI, tests, CI, security configuration, documentation, obsolete React Native artifacts, duplicated responsibilities, unfinished/generated code, hardcoded assumptions, existing technical debt. No broad refactoring during the audit — produce repository-grounded findings only.

### DEV-001 — Development Foundation
Establish only justified foundations: Gradle conventions, module boundaries, Hilt, dependency governance, environment configuration, `Clock`, IDs, application errors, logging, coroutine conventions, architectural contracts, repository interfaces where justified. No speculative infrastructure.

### DEV-002 — Security & Quality Foundation
Establish security documentation, trust boundaries, secret policy, production/debug separation, static analysis, lint, dependency scanning, secret scanning, CI quality gates, security test foundation, dependency policy. Threat-model major attack surfaces.

### DEV-003 — Design System Foundation
Build semantic color tokens, typography, spacing, shapes, elevation, motion, light/dark theme, core reusable components. Representative previews/tests where appropriate. Do not redesign every screen yet.

### DEV-004 — Canonical Data Model *(checkpoint)*
Design and document canonical domain semantics for Vision, Life Area, Goal, Goal Metric, Goal progress mode, Milestone, Project, Task, Activity, Habit, Session, Session metrics, schedules, recurrence, occurrence identity, execution states, relationships, sync metadata where appropriate. Explicitly mark each as CANONICAL / DERIVED / LOCAL STATE / SYNC METADATA — no ambiguous ownership. Major architectural checkpoint.

### DEV-005 — Room Persistence Foundation
Implement entities, relations, DAOs, indexes, converters, domain mappers, transactions, database configuration, migration strategy, database tests. Database entities stay separate from domain models.

### DEV-006 — Repository & Offline Data Layer
Implement repository contracts/implementations, local-first reads, local mutation pipeline, transaction coordination, outbox/sync preparation, error mapping, reactive flows. UI must not depend directly on Room.

### DEV-007 — Authentication & Supabase Foundation
Implement secure authentication, session handling, backend schema, ownership, RLS, authorization, environment isolation. Perform adversarial RLS tests. Security level: **S3**.

### DEV-008 — Sync Engine
Implement stable identities, versions/revisions, outbox, retry, tombstones, merge semantics, conflict detection, idempotency, offline synchronization, multi-device tests. No universal last-write-wins. Security/data-integrity critical.

### DEV-009 — Canonical Execution Engine *(checkpoint)*
Implement shared execution commands/use cases for Done, Partial, Missed, Rescheduled, In Progress, Cancelled, Session creation/edit/delete, occurrence execution, idempotency, transaction boundaries. All execution surfaces must eventually use this engine.

### DEV-010 — Recurrence Engine
Implement canonical recurrence rules, occurrence generation, lazy materialization, exceptions, skip, reschedule, stable logical identity, timezone semantics, duplicate prevention. Extensively test date boundaries.

### DEV-011 — Goals Domain
Implement goal lifecycle, goal types, `progressMode`, metrics, target/deadline, milestones/projects relationships, validation. Keep simple goal creation simple.

### DEV-012 — Activities & Sessions
Implement Activity lifecycle, Activity↔Goals, Session creation/history, multi-metric Sessions, edits/deletes, recalculation effects.

### DEV-013 — Tasks & Habits
Implement tasks, planned values, canonical actual derivation, habit rules, habit→Activity/Session execution, recurrence integration. Avoid duplicated execution logic.

### DEV-014 — Today Engine
Create the canonical Today Aggregator: Focus, tasks, activities, habits, relevant occurrences, overdue. Today UI and Widget will consume this same engine.

### DEV-015 — First Complete UI Vertical Flow *(checkpoint)*
Build one coherent real flow: Today → item → execute → canonical Session → Goal progress update → Progress representation. First major visual/product checkpoint. Use the Design System. Do not bypass domain architecture for UI convenience.

### DEV-016 — Goals UI
Implement complete Goals UX, with progressive disclosure for advanced settings.

### DEV-017 — Plan / Calendar UI
Implement Day/Week/Month/Year views using canonical scheduling/recurrence.

### DEV-018 — Activities / Habits UI
Implement activity/session/habit management and history.

### DEV-019 — Progress Calculation Engine
Implement central calculations for Week/Month/Year/All Time, Activity statistics, Planned vs Actual, Execution, trends, consistency, heatmap/cumulative data where justified.

### DEV-020 — Pace & Forecast
Implement explainable remaining/required pace/current pace/ahead-behind/forecast. Test edge cases: overdue deadlines, zero history, completed goals.

### DEV-021 — My Vision / Life Areas / Life Plan
Implement the strategic planning layer without burdening daily execution.

### DEV-022 — Life Balance *(checkpoint)*
Implement descriptive analytics for Attention, Execution, Goal Progress, Trend. Avoid pseudo-scientific life scoring.

### DEV-023 — Projects & Milestones
Complete complex goal decomposition UX and domain integration.

### DEV-024 — History / Review / Insights
Implement useful historical review and periodic reflection without duplicating analytics.

### DEV-025 — Search / Inbox / Quick Add
Implement fast capture and discovery. Preserve: capture now, organize later.

### DEV-026 — Timer Engine
Implement authoritative timer state. Integrate timer completion into canonical Session creation. Support manual Session entry.

### DEV-027 — Notifications & Reminders
Implement centralized reminder/notification architecture. Verify current Android/Google Play restrictions before selecting restricted mechanisms.

### DEV-028 — Android Home Screen Widget
Implement the production widget, sharing the Today Aggregator, Execution Engine, Timer Engine, and canonical IDs. Support appropriate widget sizes/configurations. Widget must work offline. No duplicate execution architecture.

### DEV-029 — Billing & Entitlements — **DEFERRED, explicit owner decision (see `PROJECT_STATE.md`/`DEVELOPMENT_LOG.md`)**
Implement Google Play subscriptions and entitlement architecture. Security level **S3**. Verify current Billing requirements immediately before implementation.

**Deferred rather than implemented.** This line presumes a subscriptions monetization model and a concrete entitlement matrix (which features are premium/free), but `PRODUCT_CANON.md` explicitly states monetization is "decided later (possibly ads); not built now" and no document anywhere defines a premium/free feature split. Surfaced to the product owner rather than resolved silently (`ANTI_ERROR_STANDARD.md` §4) — building the real thing now would have decided the business model (subscriptions, not e.g. ads) and invented an entitlement matrix on the owner's behalf. The owner's explicit decision: skip this task entirely and proceed to DEV-030, revisiting billing once the business model is actually decided outside this autonomous development cycle. Not a silent skip — this note, plus the fuller account in `PROJECT_STATE.md`'s "Open items requiring a decision" and `DEVELOPMENT_LOG.md`, is what keeps a future session from assuming DEV-029 is simply "next in line and unstarted."

### DEV-030 — Settings / Account / Export / Delete *(checkpoint)*
Implement settings and account lifecycle including privacy/data operations. Security-sensitive destructive flows require tests.

### DEV-031 — Offline & Conflict Hardening
Perform adversarial offline testing: long offline period, multiple devices, simultaneous independent Sessions, same-Session edits, deletion while another device is stale, retries, duplicate requests, process death, clock/timezone changes. Fix discovered invariants.

**Partially closed, explicit owner decision.** Of the nine named scenarios, three are genuinely closed with today's push-only sync architecture (retries/duplicate requests, process death, clock/timezone changes — see `PROJECT_STATE.md`'s DEV-031 findings). The other six — chiefly "multiple devices" and "deletion while another device is stale," plus the cross-device half of "long offline period"/"simultaneous independent Sessions"/"same-Session edits" — cannot be meaningfully tested at all: `:core:sync`'s `SyncTransport` has no pull/fetch-changes capability whatsoever, confirmed by code inspection, not just untested. Building that capability (watermark-based fetch-since, applying remote changes into Room, surfacing the already-existing server-side `conflict_copies` table to a client) is a genuinely new, separately-scoped architecture task, not a line item inside this one. Put to the product owner directly rather than silently expanded into or quietly dropped from this task's scope; **the owner's explicit decision: close DEV-031 with the three scenarios actually achievable today, and proceed with the rest of the roadmap** — the pull/merge sync path is tracked in `PROJECT_STATE.md`'s "Open items requiring a decision" for whenever it's prioritized. See `PROJECT_STATE.md`/`DEVELOPMENT_LOG.md` for the fuller account.

### DEV-032 — Performance & Database Optimization
Profile before optimizing: query plans, indexes, Compose recomposition, large histories, recurrence generation, Today aggregation, analytics, widget refresh, sync batches, startup. No speculative optimization.

### DEV-033 — Accessibility / Adaptive UI / Localization
Audit and improve TalkBack, content descriptions, touch targets, contrast, dynamic text, adaptive layouts, screen sizes, orientation where applicable, localization architecture.

### DEV-034 — Full Cybersecurity Audit *(checkpoint)*
Independent security review against current standards: OWASP MASVS/MASTG, Android security, Supabase/RLS, authentication, authorization, network, storage, backup, deep links, exported components, intents, widget, notifications, billing, dependencies, supply chain, secrets, logs, debug/release separation, AI-generated dependency risks, potential backdoors, abuse cases. Inspect actual implementation, not just documentation. Every discovered vulnerability gets: ID, SEVERITY, ATTACK PATH, IMPACT, FIX, REGRESSION TEST, STATUS.

### DEV-035 — Full Regression / Integration / Migration Testing
Test cross-feature invariants, particularly: one action → one execution fact; Session edit → correct recomputation; Session delete → correct reversal; offline → correct synchronization; recurrence → no duplicates; widget → same execution semantics; Goal calculations → same everywhere.

### DEV-036 — Google Play Release Hardening
Recheck current requirements rather than relying on old assumptions: target SDK, permissions, restricted APIs, data safety, privacy, billing, subscriptions, account deletion, signing, Play Integrity where justified, backup, release configuration, obfuscation/minification, crash behavior, production endpoints, debug exclusion.

### DEV-037 — Production Release Candidate Audit *(checkpoint)*
Final independent audit across Product correctness, UX, Architecture, Data integrity, Offline behavior, Sync, Security, Privacy, Billing, Performance, Accessibility, Tests, Migrations, Google Play readiness. Produce a BLOCKER / CRITICAL / HIGH / MEDIUM / LOW / IMPROVEMENT list. Release is allowed only when no unresolved Blocker/Critical issue remains.

## Checkpoints

Expect independent external architecture/product/security review after approximately: DEV-004, DEV-009, DEV-015, DEV-022, DEV-030, DEV-034, DEV-037. Do not wait at these checkpoints unless explicitly instructed to stop — instead, leave the repository in a coherent state, update `PROJECT_STATE.md`, make the checkpoint easy to review, and continue if no blocking decision exists. The reviewer may inspect several completed DEV tasks together.

## Internal Review Panel

Added when continuous autonomous operation across DEV-006...DEV-037 was confirmed (see `/DEVELOPMENT_LOG.md`), to give each DEV task's diff a second look before commit without waiting on a human in the loop for every ordinary change. Six specialized critic subagents live in `.claude/agents/`, one per concern, plus an orchestrator:

- `stepwise-architecture-reviewer` — module boundaries, centralization, ADR consistency.
- `stepwise-design-reviewer` — Design System token reuse, progressive disclosure, UX-promise violations.
- `stepwise-logic-reviewer` — domain/calculation correctness, idempotency, transaction boundaries, acceptance-criteria↔test coverage.
- `stepwise-security-reviewer` — checklist-style S0-S3 review against `docs/security/*`.
- `stepwise-adversarial-reviewer` — the "hacker" seat: actively tries to break the change (replay, forgery, injection, race conditions, client-trust bypass) rather than checking a list.
- `stepwise-user-flow-reviewer` — walks concrete end-user scenarios against `PRODUCT_CANON.md`'s promise, looking for friction or broken cascades.
- `stepwise-review-administrator` — decides which of the above a given DEV task actually needs (by security level and what it touches; the full panel runs at every checkpoint regardless), and synthesizes their findings into one BLOCKER/CRITICAL/HIGH/MEDIUM/LOW/IMPROVEMENT-sorted verdict (the same scale DEV-037's final audit uses).

A seventh agent, `stepwise-process-auditor`, checks a different concern entirely — not code correctness but whether recent work matched its own stated scope (tests that don't trace to any acceptance criterion or finding, commits that should have been batched, overpriced subagent/fork delegation), per `/ANTI_ERROR_STANDARD.md` §16. Unlike the six above, it does not run per DEV task — run it at checkpoints alongside the full panel, or whenever asked, never speculatively mid-task.

Each reviewer file documents its own exact trigger conditions and what it checks — this list is the index, not the authority; read the agent file itself before assuming what it covers.

**This panel does not satisfy `/docs/security/AI_CODE_SECURITY.md`'s independent-review requirement for S3 work.** Every reviewer here is the same AI family as the implementer, so a clean panel result is additional internal quality assurance, never the independent-author verification S3 work requires (a genuinely separate reviewer — e.g. Codex per "Other AI Agents" below, or the product owner). Never report S3 work as "reviewed and cleared" on the panel's authority alone.

A BLOCKER or CRITICAL finding blocks commit until resolved. Escalation-worthy findings (per this document's own "Stop and request a decision" list above) go to the product owner, not into a deferred-TODO note.

## Commit Discipline

For design work follow ANTI_ERROR_STANDARD.md §18. Combine related FB-D slices for one full Android and CI run on their shared head. Preserve per-package acceptance and review before closeout.

Make coherent commits. Commit messages identify the DEV task and responsibility, e.g. `DEV-009: add idempotent session completion transaction`. Avoid enormous mixed commits covering unrelated responsibilities. Do not rewrite unrelated history. Do not force-push shared branches unless explicitly authorized.

## Branch Safety

Before changing code: identify the current branch, identify the default/base branch, inspect uncommitted work, and never overwrite another agent's uncommitted changes. If another AI agent may be working in the repository, use clearly isolated branches/worktrees. Never assume exclusive ownership of the entire repository.

## Other AI Agents

Claude is currently the primary implementation engineer. Other agents (e.g. Codex, ChatGPT) may independently review or perform specifically assigned tasks. On encountering changes made by another agent: inspect them, do not blindly revert them, determine their architectural intent, integrate only when compatible, and flag contradictions. One DEV responsibility has one active implementation owner unless parallel workstreams are explicitly declared independent.

## Product Owner Interaction

Do not overwhelm the product owner with implementation details that don't require a decision. At meaningful milestones, summarize: COMPLETED, WHAT USER CAN NOW DO, IMPORTANT ARCHITECTURE DECISIONS, RISKS / BLOCKERS, TEST STATUS, NEXT DEV TASK. Keep detailed engineering state in the repository, not in chat.


## FB-P01–FB-P04 — Programme extension (§79)
Coordinate with FB-R01 after inventory. P01 library/programme editor/import and flexible scheduling/outcomes; P02 adaptive reschedule and history/adherence drill-down; P03 widget, optional timer/correction and lifetime map; P04 bidirectional calendar after identity stable, provider/security/device gate. P01–03 prioritized in FB-05 before FB-06; calendar remains approved scope, separate integration checkpoint if necessary. P1–12 tests in ARCHITECTURE.md. No mandatory detailed logging or gamification. Resolve design gates before affected implementation.

## FIX-00–15 — Product correction sequence (owner-approved 2026-12-15)

Owner-initiated pause on new features to correct a structural problem: the app's screens and creation flows had drifted to mirror internal storage entities (Task/Habit/Activity/Routine/Programme/Project/Session/Metric) instead of the single human concept of "an action," in tension with `PRODUCT_CANON.md` §68's own existing rule against this. This sequence is the current work order; see `DEVELOPMENT_LOG.md` (2026-12-15, "Owner product-correction review") for the full audit this stems from, and `ADR-030-unified-action-editor.md` for the first decision it produced.

FIX-00 (in progress) — record the architecture/decisions/rules before any code changes: audit canon for conflicts with the owner's correction plan, avoid duplicating existing documents when adding new ones, and get owner sign-off on open choices one at a time. Concretely: `ADR-030` + `PRODUCT_CANON.md` §70 done (unified action editor); still open — note here (done by this edit); create `ERROR_REGISTER.md`, `REGRESSION_MATRIX.md`, `DESIGN_PARITY.md`, `USER_SCENARIOS.md`; extract `BUTTON_BEHAVIOR.md`/`SCREEN_CONTRACTS.md` from `DESIGN_HANDOFF.md` §6/§4; create `PRODUCT_DECISIONS.md` linking `ADR/` + `DEVELOPMENT_LOG.md` rather than duplicating them; extend `PROJECT_STATE.md` with the owner's 8-value status vocabulary (NOT STARTED / ANALYZED / IMPLEMENTED / LOCALLY VERIFIED / ANDROID VERIFIED / CI VERIFIED / OWNER ACCEPTED / BLOCKED) instead of a new `IMPLEMENTATION_STATUS.md` file.

FIX-01–06 (not started, must be designed together per the owner's own instruction): the Unified Action Editor itself (progressive disclosure: name/steps/date/time/repeat visible immediately, everything else behind one "Дополнительные параметры" disclosure; a simple action upgrades to steps/repeat in place, never via a new object); the three coexisting scheduling variants (identical daily steps / different steps per weekday / day-sequence with reusable, copyable day templates) against the existing unified `schedules` table — verify sufficiency before assuming an ADR-level schema extension is needed; the unified three-state mark system (○→🟢→🟠→○, always correctable, synced across Today/Plan/Lists/Progress).

FIX-07–15 (not started): Life Areas simplified flow (preset icons/colors, no mandatory category); simplified Goals model (fact-only/count/time/value/milestone without forcing numeric fields up front — FIX-08 already has its first decision, reusing `GoalProgressMode.MANUAL` for fact-only goals, see `DEVELOPMENT_LOG.md`); Lists distinct from "action with steps" (Apple Reminders/Microsoft To Do model); the 13 flagged gaps (templates, copying, pause, reschedule-scope disambiguation, multi-session-per-day, optional sets/reps/weight never shown to a simple-task creator, undo, history preservation after routine edits, partial-completion statistics semantics, empty states, search depth into steps, draft autosave, backup/restore); update/stability work.

Process for all of FIX-00–15: the 12-level verification chain (user action → Compose UI → event handling → ViewModel/state → UseCase → business rules → Repository → DAO → database → re-read → dependent-screen updates → persistence after restart) for every fix; the SC-001...010 user-scenario test matrix; the fixed per-feature status vocabulary above; one short Вариант 1/Вариант 2 question at a time when a real product decision is needed, never blocking unrelated independent work while waiting; never mark a stage complete while mandatory scenarios remain unverified without disclosing it.
