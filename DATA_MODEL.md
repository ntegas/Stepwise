# Data Model

Reconciled against the Master Product Concept (`/CLAUDE.md`, §1–77). This supersedes the Phase 0 data model: the biggest change is that **no entity stores its own progress as an editable column** (§62) — Goal progress, Life Area aggregates, and every period rollup are views computed live from `sessions` / `session_metric_values` / `goal_activity_links` (B8 — no intermediate `progress_events` table), never a cached number a trigger writes and something else could desync from. The Phase 0 migration (`0001_init.sql`) predates this correction and will be superseded by a Phase 2 migration built against this document — it is not reused as-is.

All tables carry `user_id uuid references auth.users` and RLS restricting rows to their owner (single-tenant-per-account; no sharing/networking, §69).

## Entity list (§64)

`User · Vision · LifeArea · Goal · Milestone · Project · Task · Activity · Habit · Schedule/RecurrenceRule · RecurrenceOccurrence · Session · SessionMetricValue · ProgressEvent · Metric · GoalActivityLink · Skill · Reminder · Review · Insight · Profile/Settings`

## The canonical Kotlin domain model (DEV-004)

This document describes the entities conceptually and their Postgres shape. The **authoritative, field-by-field CANONICAL / DERIVED / LOCAL STATE / SYNC METADATA ownership tagging** `/ROADMAP.md`'s DEV-004 requires ("no ambiguous ownership") lives as KDoc directly on the actual Kotlin types in `core/model/src/main/kotlin/com/stepwise/core/model/` — kept there rather than duplicated here, per `/ANTI_ERROR_STANDARD.md` §1: a tag on a field and the field itself can never drift apart if they're the same place in the source, whereas a parallel doc listing would need to be kept in sync by hand. Read this document for *what an entity means and why*; read `:core:model` for *exactly what owns each field*. Highlights worth stating here since they affect this document's own field lists:

- **SYNC METADATA** actually carried on the domain model is narrower than the full "sync metadata columns" list below: `updated_at`, `version`, `deleted_at` (`SyncMetadata.kt`) — `sync_status` is deliberately **excluded** as **LOCAL STATE**, not a domain fact (it only tracks whether *this device's* outbox has a pending write; it belongs to `:core:database`'s Room entity, DEV-005, not `:core:model`).
- `Metric` carries no `user_id` and no sync metadata at all — read as a genuinely global, shared reference catalog (`/DATA_MODEL.md`'s own `metrics` section is the one entity that never mentions `user_id`), not per-user data.
- Every polymorphic owner/source reference (`schedules.owner_id`, `sessions.source_id`, `goal_activity_links.source_id`) is a plain `String` on the Kotlin side too, not a typed ID — the `*_type` column is the discriminant a mapper resolves it through, matching this document's own Postgres shape rather than introducing a different pattern at the Kotlin layer.
- `RecurrencePattern` (daily/weekly/every-N-days/monthly/custom, `/ARCHITECTURE.md` §13) and `RecurrenceOccurrence`'s deterministic-ID computation (`OccurrenceIdentity.kt`, decision B9) are modeled and unit-tested in `:core:model` — genuinely verifiable in this sandbox (pure Kotlin/JVM, no Room/network), unlike `:core:designsystem`.

## The concrete Room schema (DEV-005)

`:core:database` (`core/database/src/main/kotlin/com/stepwise/core/database/`) is the physical SQLite schema behind every entity above — one Room `@Entity`/`@Dao` pair per `:core:model` type, plus a `toDomain()`/`toEntity()` mapper pair, so Room's own types never leak past this module's boundary (`/ARCHITECTURE.md` §5). It adds nothing conceptually new to this document: `SyncColumns` is `SyncMetadata`'s exact 3-column shape `@Embedded` into every syncable entity, and `Converters` (one class, centralizing every `@TypeConverter`) is how the Kotlin-level types above (`Instant`, `LocalDate`, `LocalTime`, enums, `RecurrencePattern`) actually get stored as SQLite primitives. `Metric` is the one entity with neither `user_id` nor sync columns, matching its "global catalog" status above.

A genuine bug was found and fixed while writing this layer: `Vision` (`:core:model`, DEV-004) originally carried both its own `updatedAt` field and `sync.updatedAt` — two columns where this document's `visions` section (above) has always specified exactly one `updated_at`. Fixed by removing the duplicate field from `Vision` itself; this section's own field list was already correct and needed no change.

## Strategic layer

### `visions`
Free text, optional (§5). `id, user_id, life_area_id (nullable — null = whole-life vision), content, updated_at`.

### `life_areas`
User-defined, fully customizable (§6). `id, user_id, name, icon, category, sort_order, archived`.

### `goals`
`id, user_id, life_area_id (nullable), project_id (nullable), title, type (cumulative|quantity|distance|financial|target|frequency|percentage — §11), target_value, unit, deadline, priority, category, description, status (active|paused|completed|archived — §13, independent of any session/task status), created_at`.

`current_value` is **not a column** — see [Goal progress is a view](#goal-progress-is-a-view-not-a-column) below.

### `milestones`
Optional stages of a Goal (§14). `id, goal_id, title, sort_order, percent_or_status`.

### `projects`
Optional grouping of Tasks under a Goal (§15). `id, user_id, goal_id (nullable), life_area_id (nullable), title`.

## Doing layer

### `activities`
Ongoing activity, independent of any Goal (§19–20). `id, user_id, life_area_id (nullable), title, icon, archived`. No `default_goal_id` column — Activity↔Goal links are many-to-many (§21), modeled by `goal_activity_links` below, not a single FK.

### `habits`
Regularity rule, distinct from Activity (§31). `id, user_id, activity_id (nullable — the "what"), title, target_value, metric_id, archived`. A Habit's own Goal links go through `goal_activity_links` too (source_type = `habit`), the same mechanism Activities use — one fan-out path, not two.

### `tasks`
`id, user_id, goal_id (nullable), project_id (nullable), life_area_id (nullable), title, date (nullable — null = Inbox/Unscheduled, §17), time, deadline, duration, priority, reminder_id (nullable), metric_id (nullable), planned_result, goal_impact_score (0–100, §50), archived`. Almost every field beyond `title` is optional, per §16.

**Correction found at DEV-004** (`/ANTI_ERROR_STANDARD.md` §2 — a real inconsistency, resolved with stated reasoning, not silently picked): this list previously also named `actual_result` and `status` as columns here, but `/ARCHITECTURE.md` §6's decision **B1** states plainly that "Task has no independently-editable actual-execution field" — anything the UI shows as "Task Actual"/"Task Status" is a read projection off the Task's linked `sessions`, never a second place either value can be entered. Treated the same way this document already treats `goals.current_value` (§62 — a view, not a column): both are **not stored columns** on `tasks` at all. `/ARCHITECTURE.md` is what this document is meant to conform to (its own §5 doc-hierarchy statement), so B1 wins this tension. See `core/model/.../Task.kt` for the full reasoning inline.

### `schedules` (unified Schedule/RecurrenceRule, §33)
One recurrence engine for Task, Activity, and Habit — not three. `id, user_id, owner_type (task|activity|habit), owner_id, rule (RRULE-style: days of week, time, interval), starts_on, ends_on (nullable)`. Occurrences (what shows up on a given day in Plan/Calendar, §35) are computed from this rule at read time, not pre-materialized as rows.

### `recurrence_occurrences` (materialized occurrences, §35, `/ARCHITECTURE.md` §13)
Not in this document before DEV-004 — `/ARCHITECTURE.md` §13 described the concept but deferred "the occurrence table's exact shape" to this Canonical Data Model layer. A row exists only once an occurrence needs to carry individual state; the common case (an unmodified date the rule implies) is a **virtual** occurrence, not a row at all. `id` (a **deterministic** hash of `(recurrence_rule_id, occurrence_date)`, decision B9 — not a randomly chosen UUID, so two devices that independently materialize "the same" occurrence converge on one row), `recurrence_rule_id, occurrence_date, rescheduled_to_date (nullable), skipped, session_id (nullable — set once executed)`.

## Metrics, Sessions, and the multi-goal fan-out

This is the mechanically trickiest part of the concept (§21, §23, §60–62) — worth walking through end to end.

### `metrics`
A catalog of measurable dimensions, each with a canonical storage unit: `duration_minutes, distance_km, count, pages, amount_minor_units (money, stored as integer minor units + currency), weight_kg`, etc. `id, key, canonical_unit`. Display conversion (km↔mi, kg↔lb, currency symbol) happens in the client from the user's Settings unit preference (§58) — the stored value is always the canonical unit, so analytics never has to guess which unit a historical row used.

### `goal_activity_links`
The mechanism behind §21 ("one Activity can update multiple Goals, each via a different metric") and behind Habit→Goal links (§22): `id, source_type (activity|habit), source_id, goal_id, metric_id`. Example: Activity **Running** has two rows here — (Running, Goal "Run 500km", metric distance_km) and (Running, Goal "100 Hours Running", metric duration_minutes). One Session against Running fans out to both Goals automatically, each reading the metric it cares about.

### `sessions`
The record of one real occurrence (§22). `id, user_id, source_type (task|activity|habit), source_id, date, status (§25), client_event_id (unique per user — a defense-in-depth submission marker, §60), notes`.

**`started_at` (nullable), `paused_at` (nullable)** — added at DEV-026 (Timer Engine, `ADR-012`/`ADR-018`), closing a gap found while scoping that task: `ADR-012` and `/ARCHITECTURE.md` §19.8 both already assumed a Timer's `startedAt` field existed on `Session`, but neither this document nor the actual Kotlin/Postgres schema had ever defined it — Timer was accepted at the concept/status level (`ExecutionStatus.IN_PROGRESS`, §25) well before any task actually built it. Both are only ever non-null while `status = IN_PROGRESS`. A Timer finalized via Save (`StopTimerUseCase` delegating to `CompleteOccurrenceUseCase`) reads back `null` for both — `CompleteOccurrenceUseCase`'s own `Session` reconstruction never names these two fields, so they fall back to their `null` default on every completion, Timer-originated or not, with no change needed to that already-reviewed class. A Timer discarded via Cancel (tombstoned by the already-existing `DeleteSessionUseCase`) leaves whatever they last were on the now-deleted row — harmless, since every `isDeleted` row is already excluded from every read path. Either way, nothing reads them once the Session has left `IN_PROGRESS`; elapsed time by then is whatever `actual_value` the matching `session_metric_values` row recorded. `started_at` is the instant a Timer began (or was last resumed, per `ADR-018`'s shift-forward-on-resume mechanism); `paused_at`, non-null, means the Timer is currently paused with elapsed time frozen at `paused_at − started_at`. See `ADR-018` for the full mechanism, including why this is two timestamps and not a persisted running-total counter (forbidden by §62/ADR-004).

**A real inconsistency found and resolved here (DEV-009, same `/ANTI_ERROR_STANDARD.md` §2 mechanism already used for the Task `actual_result`/`status` correction at DEV-004 and the `progress_events` correction at DEV-007)**: this line previously called `client_event_id` "the idempotency key" outright. `/ARCHITECTURE.md` B4 states plainly that `sessions.id` itself — not `client_event_id` — "*is* the idempotency key: sync is always an upsert keyed on it," and §19.4 extends this further (a Session completing a known occurrence gets a *deterministically derived* `id`, not even a random one, specifically so a double-tap collapses locally before sync). `0003_sync_engine.sql`'s trigger and `:core:sync`'s `SyncEngine` (DEV-008) both key every compare-and-swap/upsert off `id` — never off `client_event_id`, which the backend only enforces as a unique-per-user constraint and nothing reads back for conflict resolution. `/ARCHITECTURE.md` §5's own doc-hierarchy statement makes it, not this section, authoritative, so B4 wins the same way B1/B8 won their own Task/`progress_events` tensions. Fixed the wording here to describe what `client_event_id` actually does (a defense-in-depth marker against a genuinely duplicated submission reaching the server twice under a different `id`, e.g. a buggy client retry that forgot its own prior `id`) rather than overstating its role.

### `session_metric_values`
A Session can carry more than one metric (§23 — Running has both duration and distance). `id, session_id, metric_id, planned_value (nullable), actual_value`.

### `progress_events` — not a stored table (correction found at DEV-007)

**Real inconsistency found and resolved here** (`/ANTI_ERROR_STANDARD.md` §2, same resolution mechanism already used for the Task `actual_result`/`status` correction at DEV-004): this section previously described `progress_events` as a table a DB trigger writes rows into on `session_metric_values` insert/update. That directly contradicts `/ARCHITECTURE.md`, which states three times, unambiguously (§7 Persistence Architecture: "`ProgressEvent` is one of these views, not a stored table (B8)"; §12 Progress Event Architecture: "`ProgressEvent` is not retained as a separate persisted entity (B8)... computed fresh from `session_metric_values` and `goal_activity_links` rather than stored as its own row"; §15 Analytics Architecture: "no intermediate `progress_events` table — B8") that B8 rejected a stored table in favor of a pure derivation. This section predates B8 and was never updated to match — `/ARCHITECTURE.md` §5's own doc-hierarchy statement makes it, not this section, authoritative, so B8 wins the same way B1 won the Task tension.

The fan-out (§24, §62) is instead computed live, on read: for each `session_metric_values` row, join `goal_activity_links` on `(source_type, source_id, metric_id)` to find every Goal that cares about that metric, and derive `amount` per match — directly inside the `goal_progress` view (below) and any other view that needs this join, never materialized as its own row anywhere. A Task completion without any Activity/Goal link contributes nothing — that's fine, not every Task feeds a Goal. Building this derivation is DEV-019's job (Progress Calculation Engine); DEV-007's backend schema intentionally stops at the structural/write-path tables and does not include this view yet (see `PROJECT_STATE.md`'s DEV-007 findings).

### Goal progress is a view, not a column

This is the §62 correction from Phase 0: `goals.current_value` must not be a stored field a trigger increments, because a stored running total is exactly the "independently maintained number that can desync" §62 forbids. Instead, a view `goal_progress` computes it live:
- `cumulative | quantity | distance | financial | frequency` → `SUM(amount)` over the live `session_metric_values ⋈ goal_activity_links` join for that goal, all time (the fan-out above — no intermediate table to sum over).
- `target` (e.g. weight) → the `actual_value` from the most recent `session_metric_values` row linked to that goal (a moving-toward-target reading, not a sum).
- `percentage` → same "most recent reading" logic, or derived from linked Milestones' completion if the Goal is a project-style rollup.

Editing or deleting a `session_metric_values` row changes what that live join produces on its very next read — so §61 ("edit/delete recomputation") falls out of the architecture for free instead of being a separate recompute step someone has to remember to call, and with no trigger-maintained row that could lag behind the edit.

### Other rollup views

`activity_stats_weekly/monthly/yearly/lifetime`, `life_area_balance` (Attention / Execution / Goal Progress / Trend, kept as **separate** figures per §63, never blended into one score), `goal_pace`, `goal_forecast`, `execution_rate` — all computed from `sessions` / `session_metric_values` / `goal_activity_links` directly (the same live join as `goal_progress` above, never a `progress_events` table). Every client (Android now, iOS and the parked web app later) reads these same views, so none of them re-implement the math.

## Supporting entities

- **`skills`** — `id, user_id, title`, plus `skill_sources` (`skill_id, activity_id | goal_id`) mapping which Activities/Goals feed it. Skill "level" is a read-time aggregation over the linked Activities' stats — never a manually incremented value (§51).
- **`reminders`** — `id, user_id, owner_type (task|habit), owner_id, minutes_before`. Relative-only (`ADR-019`, DEV-027) — no stored `fires_at`/absolute instant and no separate `channel` column: the concrete fire instant is resolved fresh from the owner's own current schedule every time this reminder is (re)armed (same "derived, not an independently-mutable value" principle `ADR-004`/`ADR-018` already apply), and the notification channel is derived from `owner_type` (`TaskReminder`/`HabitReminder`) rather than stored redundantly. At most one `reminders` row per Task/Habit, referenced by that owner's own `reminder_id` FK (nullable, `on delete set null`).
- **`reviews`** — Weekly Review (§53), auto-generated: `id, user_id, period_start, period_end, summary (jsonb: goals progressed, planned/actual/execution, strongest/weakest life area)`, read-only once generated.
- **`insights`** — Behavioral analytics/recommendations (§54–55): `id, user_id, kind, message, related_goal_id (nullable), status (new|applied|ignored), created_at`.
- **`settings`** (§58, `ADR-021`, DEV-030) — one row per `auth.users.id` (the FK itself is the primary key, not a separate client-generated `id`, since this entity is always 1:1 with the account, never multiple): `language, units, currency, theme, notifications_enabled, widget_detail_level` (the field `ARCHITECTURE.md` §19.11/`ADR-020` deferred). Syncs via the already-decided "low-risk scalar metadata" last-write-wins tier (`ARCHITECTURE.md` §9) — `updated_at`/`version` apply, but `deleted_at` does not: a `settings` row has no soft-delete state of its own (there is no "delete my settings but keep my account" concept) and is removed only by `ON DELETE CASCADE` when the owning `auth.users` row is hard-deleted (`ADR-021`'s account-deletion mechanism). "Account" and "Backup/Sync configuration," two of §58's ten named items, are deliberately **not** fields here — see `ADR-021` for why (actions and a read-only display, respectively, not stored state).

## Inbox, Overdue, Archive (§17–18, §57)

No separate tables — these are *views over `tasks`*, not distinct entities: Inbox = tasks where `date IS NULL AND NOT archived`; Overdue = tasks where `date < today AND status NOT IN (done, cancelled)`; Archive = `archived = true` on Goals/Projects/Activities/Habits/Life Areas (extended to Life Areas at DEV-021 — `life_areas.archived` already existed since the original schema, §6, but had no reader filtering on it until DEV-021's Life Plan overview needed to tell "actively planning around" apart from "kept for history"). Keeping these as filters rather than separate tables avoids a second place a task's state could drift out of sync with its row in `tasks`.

A **Goal that already references an archived Life Area keeps that reference** — archiving a Life Area never touches `goals.life_area_id` on any Goal already attached to it (DEV-021's "archiving doesn't delete history" criterion). Only new attachment is affected: the Goal form's Life Area picker (UI layer) excludes archived Life Areas from the list offered for a *new* selection. `CrossEntityOwnership.verifyLifeArea` (domain layer) deliberately does **not** reject attaching to an archived Life Area — it only rejects a *deleted* one — because that check also re-runs on every edit of a Goal that already has the attachment, and rejecting "archived" there would break editing an unrelated field of a Goal whose Life Area was archived after the fact.

## Sync metadata columns (applies to every synced table)

Every table that syncs between device and backend (i.e. everything above except pure read-time views) carries the same sync metadata columns, so the sync engine (`/ARCHITECTURE.md` §9, ADR-006) has one uniform shape to reason about rather than a per-table special case:

- `id: UUID` — client-generated, stable across devices; this is what makes independent-Session convergence and deterministic occurrence identity (`/ARCHITECTURE.md` §9, ADR-005) work without a server round-trip to get an ID first.
- `updated_at` — last-write timestamp, used by the low-risk-metadata last-write-wins path.
- `version` — monotonically incremented on every write, used by the version-checked conflict path for progress-affecting entities (Sessions, materialized occurrences) so a stale write is detected rather than silently overwriting newer data.
- `deleted_at` — tombstone marker; a delete sets this rather than removing the row, so a stale offline device's edit to an already-deleted record doesn't resurrect it (`/ARCHITECTURE.md` §9, ADR-006).
- `sync_status` — local-only (not synced itself): tracks whether a row has pending outbound changes, is confirmed synced, or is in conflict, for the offline-first outbox (`/ARCHITECTURE.md` §9.1).

This list originated in the now-superseded `/ARCHITECTURE.md` §29 ("Recommended Implementation Sequence") and is preserved here as the canonical, single location for it — §29 is superseded by `/ROADMAP.md`'s DEV-004 (Canonical Data Model) and DEV-008 (Sync Engine), which is where these columns get their concrete Room/Postgres schema.

## Relationships at a glance

```
users 1─* visions, life_areas, goals, activities, habits, tasks, projects
life_areas 1─* goals, tasks, projects   (all optional)
goals 1─* milestones
goals 1─* projects (optional) ─ 1─* tasks
activities/habits *─* goals   via goal_activity_links (+ metric_id)
tasks/activities/habits 1─* schedules   (owner_type + owner_id)
schedules 1─* recurrence_occurrences   (deterministic id, decision B9)
recurrence_occurrences 0─1 sessions   (set once executed)
tasks/activities/habits 1─* sessions   (source_type + source_id)
sessions 1─* session_metric_values
session_metric_values *─* goals   via goal_activity_links, joined live on read (fan-out per linked goal, no stored progress_events row — B8)
skills *─* activities/goals   via skill_sources
```


## Routine composition extension (§78; deployed schema, ADR-023–027)

**Corrected 2026-12-15 (FIX-01–06 batch) — this section previously read "design gate, not deployed schema" and "no physical schema is approved by this note alone." That was accurate when first written but went stale without a corresponding update once the schema actually shipped; confirmed stale by direct inspection of `core/database/.../DatabaseMigrations.kt` (the `compositions`/`composition_revisions`/`composition_placements` tables, ADR-023's own migration) and ADR-023 through ADR-027, which record the real, reviewed, shipped design.**

Routine's durable ordered membership, independent per-child schedule, and stable historical association to its occurrence is the `compositions`/`composition_revisions`/`composition_placements` table set (ADR-023): an effective-dated revision model (a membership/schedule edit takes effect the next local calendar day, never rewriting a past day's already-resolved facts) rather than a mutable live membership row. `CompositionPlacement` reuses existing Task/Activity/Habit source identities (`sourceType`/`sourceId`) and carries its own independent `RecurrencePattern`/`startsOn`/`endsOn` — a Routine's steps are not forced onto one shared schedule. No independent mutable routine completion, aggregate duration, or progress column exists; parent status is derived from eligible child execution facts (`CompleteOccurrenceUseCase`/`CompleteCompositionDayUseCase`), matching the original design intent. Reschedule/shift semantics and period attribution are ADR-024's; duration/timer reuse and lifetime practice hours are ADR-025's.


## Programme extension (§79; deployed schema, ADR-023–027)

**Same correction as §78** — Programme shares the same `compositions` table set (`CompositionKind.PROGRAMME`), not a separate design gate. Reusable ordered content, date/stage mapping, optional time/duration, on-demand execution and historical association are the same `CompositionRevision`/`CompositionPlacement` rows §78 describes, reusing existing activity/schedule/session/goal links. Occurrence identity is preserved across moves per ADR-024. Parent-only Partial and duration provenance are decided in ADR-025 (lifetime practice hours in secondary Progress, no gamification, per `PRODUCT_CANON.md` §79). Calendar-import mappings (owner/provider/calendar/event/occurrence) remain a separate, later concern from this execution-truth schema and are not implied by it.
