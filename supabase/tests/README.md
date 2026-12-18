# RLS test harness (local Postgres, no Supabase project required)

Six test scripts live here, each exercising real Postgres behavior against this schema — not a
description of intended behavior, actually-executed tests:

- `rls_adversarial_test.sql` — against `/supabase/migrations/0002_canonical_schema.sql` (DEV-007).
- `sync_engine_adversarial_test.sql` — against `/supabase/migrations/0003_sync_engine.sql`
  (DEV-008): the `enforce_sync_metadata()` trigger and `conflict_copies` RLS/CHECK constraint.
  Run this one after applying both 0002 and 0003 to the same database.
- `calculation_views_manual_check.sql` — against `/supabase/migrations/0004_calculation_views.sql`
  (DEV-019): seeds one representative row per `GoalProgressMode`/`ExecutionStatus` branch and
  asserts `goal_progress`/`execution_rate`/`activity_stats_lifetime`'s output against
  `/CALCULATION_ENGINE.md`'s own formulas by hand. Run after applying 0002, 0003, and 0004 to the
  same database. Not an adversarial/RLS test (no cross-user attempt here) — a correctness check
  for the calculation formulas themselves, the Kotlin/SQL parity half of DEV-019's own
  completion criteria.
- `pace_forecast_views_manual_check.sql` — against `/supabase/migrations/0005_pace_forecast_views.sql`
  (DEV-020): seeds one Goal per `PaceForecastResult` state (`on_track`/ahead, `on_track`/behind,
  `already_reached`, `no_history_yet`, `deadline_passed`, `not_applicable` × 2) and asserts
  `goal_pace`/`goal_forecast`'s output against `/CALCULATION_ENGINE.md`'s "Pace & Forecast"
  formulas by hand, each test Goal on its own Activity (sharing one would sum every test Goal's
  Sessions into each one's `currentValue` — the exact mistake this script's own first draft made
  and caught by re-running after seeding, before trusting the result). Run after applying 0002,
  0003, 0004, and 0005 to the same database.

- `life_balance_views_manual_check.sql` — against `/supabase/migrations/0006_life_balance_views.sql`
  (DEV-022, checkpoint): seeds one scenario covering source_life_area's three branches (Activity,
  Habit resolved via its own linked Activity, Unmapped with no `life_area_id` at all), a session
  with no `duration_minutes` reading (attention_minutes null, not a false zero, while still
  counted in session_count), a Goal per status (active/paused/archived) to check
  `life_balance_goal_counts` against `GoalCountsByStatus`, an **archived** Life Area with its own
  Session and Goal (must be absent entirely from both views, not present with zero/null values),
  an active Life Area with zero Goals (must still get an explicit 0/0 row - `life_balance_goal_counts`
  is entity-driven, `FROM life_areas`), and a soft-deleted Activity with an existing Session (must
  fall into Unmapped, the same "map lookup on an absent key returns null" fallback
  `buildLifeAreaIndex` gives a deleted/unknown source, never pinned to its last-known Life Area
  forever). Deliberately never joins through `goal_activity_links` — every source's own direct
  `life_area_id` (or, for a Habit, its linked Activity's) is attribution enough, by construction
  the same way DEV-019's own fan-out bug taught this project to avoid. Run after applying 0002,
  0003, 0004, 0005, and 0006 to the same database.
- `calculation_views_rls_adversarial_test.sql` — against every view in `0004_calculation_views.sql`,
  `0005_pace_forecast_views.sql`, and `0006_life_balance_views.sql` (added at DEV-022's checkpoint
  security review): seeds two users with identical-shaped data and asserts, run as `app_user` (not
  the migration role), that querying any of these views with no `user_id` filter at all never
  returns the other user's rows. This closes a BLOCKER two independent DEV-022 reviewers found:
  none of these views had declared `WITH (security_invoker = true)`, so a plain Postgres view (the
  default, pre- and post-PG15) evaluates its query AS THE VIEW'S OWNER, not the querying role —
  RLS on the underlying tables is then silently bypassed regardless of how correct those policies
  are (Supabase's own Database Linter has a named rule for exactly this, "Security Definer View").
  All views in 0004/0005/0006 now declare it; this script is the proof that fix actually closes
  the gap, not just the documentation claiming it does — confirmed by deliberately reverting it on
  a test copy of the full view chain first and watching the leak reproduce (both users' rows
  visible to each other), then confirming the fix (as shipped) closes it again. Run after applying
  0002, 0003, 0004, 0005, and 0006 to the same database.

All six need a Postgres 13+ server (any local install works; last run against Postgres 16) and
`auth_shim.sql`, a small checked-in shim reproducing just enough of Supabase's `auth` schema for
RLS to evaluate the same way it will against a real project:

```sql
create schema if not exists auth;
create table auth.users (id uuid primary key, email text);

create or replace function auth.uid() returns uuid
language sql stable
as $$
  select current_setting('request.jwt.claim.sub', true)::uuid
$$;
```

This mirrors Supabase's own `auth.uid()` — it reads a per-request Postgres session setting that
Postgrest populates from the caller's JWT `sub` claim in a real deployment; the test scripts fake
that same setting directly with `set_config('request.jwt.claim.sub', '<uuid>', false)` to
simulate "request arrives authenticated as this user" without needing a running Supabase
instance or a real JWT.

## Running it

```bash
createdb stepwise_rls_test
psql -d stepwise_rls_test -c "create role app_user login;"   # skip if it already exists
psql -d stepwise_rls_test -f auth_shim.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0002_canonical_schema.sql
psql -d stepwise_rls_test -f rls_adversarial_test.sql

# Sync engine (DEV-008) — same database, apply 0003 on top first:
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0003_sync_engine.sql
psql -d stepwise_rls_test -f sync_engine_adversarial_test.sql

# Calculation views (DEV-019) — same database, apply 0004 on top too. Runs as the migration
# role, not app_user - this script checks formula correctness, not RLS, and seeds its own user.
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0004_calculation_views.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f calculation_views_manual_check.sql

# Pace & Forecast views (DEV-020) — same database, apply 0005 on top too:
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0005_pace_forecast_views.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f pace_forecast_views_manual_check.sql

# Life Balance views (DEV-022) — same database, apply 0006 on top too:
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0006_life_balance_views.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f life_balance_views_manual_check.sql

# Calculation-view RLS adversarial test (DEV-022 checkpoint security review) - same database,
# 0004/0005/0006 already applied above. Runs as app_user, unlike the three manual-check scripts.
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f calculation_views_rls_adversarial_test.sql

# Timer Pause/Resume (DEV-026), Reminders + its ownership trigger (DEV-027), and Settings
# (DEV-030) - same database, apply 0007/0008/0009/0010 on top too. rls_adversarial_test.sql
# itself already covers all three (reminders + its ownership trigger were added at DEV-027,
# settings at DEV-030) - this is just the missing apply step this README never documented
# until DEV-030 (0007/0008/0009 were applied and tested in those tasks' own sessions, but this
# file's own run instructions were never updated to say so):
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0007_timer_pause_resume.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0008_reminders.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0009_reminders_owner_ownership.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0010_settings.sql

# Skills (FB-D08 bucket 4, ADR-029) and its ownership trigger - same database, apply 0011 on
# top too. rls_adversarial_test.sql itself already covers skills/skill_sources (added in this
# same pass, closing a CRITICAL finding from this feature's own security review: it had shipped
# with zero RLS/ownership test coverage) - this is the apply step.
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f ../migrations/0011_skills.sql
psql -d stepwise_rls_test -v ON_ERROR_STOP=1 -f rls_adversarial_test.sql
```

`app_user` must be a plain login role with **no** superuser/BYPASSRLS attribute and must not own
any table in the schema — RLS is bypassed for both, so running this as the migration role would
silently test nothing. Each test script grants `app_user` the table-level privileges it needs
(RLS restricts *which rows* a grant can touch, not whether the grant exists at all) and then does
`set role app_user;` for the remainder of the script.

## What `rls_adversarial_test.sql` checks, and what it doesn't

Covers `/docs/security/SECURITY_TEST_MATRIX.md` rows 1 (cross-user SELECT), 2 (cross-user
UPDATE/DELETE), 5 (tombstone visibility: owner still sees it, another user still doesn't), and 8
(a client-claimed `user_id` on INSERT is rejected outright, not silently reassigned) across both
directly-owned tables and the nested-ownership ones (`milestones`, `goal_activity_links`,
`session_metric_values`, `recurrence_occurrences`, `skill_sources`), plus the `metrics`
global-catalog policy (readable by anyone, writable by no ordinary authenticated role), the
true-anonymous case (no JWT claim set at all), and the ownership-consistency triggers that close
a confirmed cross-user forgery path through a polymorphic reference (DEV-007 review, adversarial
reviewer — see `0002_canonical_schema.sql`'s own header; extended for `skills`/`skill_sources` at
FB-D08 bucket 4, closing a CRITICAL finding from that feature's own security review that it had
shipped with no such test at all).

## What `sync_engine_adversarial_test.sql` checks, and what it doesn't

Covers: `enforce_sync_metadata()` discards a client-forged `version`/`updated_at` on both INSERT
and UPDATE, on a metadata-tier table (`goals`) and a progress-affecting one (`sessions`) — the
specific property the compare-and-swap conflict pattern in `/ARCHITECTURE.md` §9.1/ADR-006
depends on (a stale client can't beat the CAS filter by also forging a higher version in the
body); `conflict_copies`' `table_name` CHECK constraint rejects a table outside the
progress-affecting set; its RLS INSERT policy rejects a claimed `user_id` that doesn't match
`auth.uid()`; cross-user SELECT denies; and, since no UPDATE/DELETE policy exists at all, even
the row's own owner cannot modify or remove a conflict copy once written (append-only, RLS's
default-deny with no matching policy, not a gap). It does not re-test anything
`rls_adversarial_test.sql` already covers (ordinary cross-user SELECT/UPDATE/DELETE on the
pre-existing tables) and does not exercise every one of the 13 triggered tables individually —
one metadata-tier and one progress-affecting table stand in for the shared trigger logic, since
the trigger function itself (not the per-table wiring) is what the test targets.

Every check in both scripts is a machine-checkable assertion (`assert_eq`, or a `DO` block
expecting a specific error) that raises an exception on mismatch — not a printed row count a
human has to eyeball. A clean run means `psql`'s exit code is 0 and the script's last line of
output is "All assertions passed"; any regression fails loudly and stops the script immediately.

Neither script tests: Supabase Auth itself (token issuance/refresh/revocation — this harness has
no real Auth server, just a static `auth.users` row and a faked claim), Edge Functions / the
service role, or anything above the database layer. And per
`/docs/security/AI_CODE_SECURITY.md`, a clean run of either file is real evidence that the
policies behave as documented under the cases tested here — it is not, by itself, the
independent review S3 work requires, since the same AI wrote both the migrations and these
tests. The DEV-008 security reviewer additionally flagged `0003_sync_engine.sql` specifically as
S3-adjacent despite the task's overall S2 classification, given how much of the conflict model's
integrity rests on this one trigger — see `/PROJECT_STATE.md`'s DEV-008 findings.
