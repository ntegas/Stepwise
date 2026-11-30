-- Stepwise Phase 2 schema — Life Balance's views (DEV-022, /ROADMAP.md, a checkpoint).
--
-- CALCULATION_ENGINE.md's "Life Balance" section is the binding specification; see it for the
-- full reasoning behind every formula below. Several things carried over from that document,
-- stated here too since a reader of SQL alone shouldn't have to cross-reference it to see why:
--
-- 1. **Every source's own direct `life_area_id` is used, never `goal_activity_links`.** A Habit
--    has no `life_area_id` column of its own — it falls back to its linked Activity's, exactly
--    matching `:domain`'s `GetLifeBalanceUseCase.buildLifeAreaIndex`. Routing through the
--    many-to-role Goal-Activity link table instead would reintroduce the one-Session-fans-out-
--    across-several-rows shape DEV-019's own CRITICAL bug in `activity_stats_weekly` (etc.)
--    already taught this project to avoid — this file avoids it by construction, the same way
--    the Kotlin side does, not by a dedup step after the fact.
-- 2. **Trend is deliberately not a column here.** `activity_stats_weekly` (0004) has no "trend"
--    column either — a caller compares two adjacent period rows in application code
--    (`GetActivityStatsUseCase.previousInputsFor`). Life Balance's own Attention-percent-change
--    Trend follows the identical convention: `:domain`'s `GetLifeBalanceUseCase` compares this
--    period's `attention_minutes` to the immediately preceding period's, not this file.
-- 3. **`WITH (security_invoker = true)` on every view below** (added at this task's own
--    checkpoint security review, and retrofitted onto 0004/0005 at the same time — see those
--    files' own headers). Without it, a view runs as its owner, not the querying role, so RLS on
--    the underlying tables is silently bypassed regardless of how correct those policies are —
--    this is a Postgres-wide trap (Supabase's Database Linter has a named rule for it, "Security
--    Definer View"), not something `activities_check_ownership`-class triggers alone prevent.
-- 4. **A soft-deleted source (`deleted_at` set) resolves the same as a source with no Life Area
--    at all: Unmapped, never its last-known Life Area forever.** `source_life_area`'s three
--    branches each filter `deleted_at is null`; `life_balance_sessions` LEFT (not inner) JOINs
--    against it, so a Session whose source no longer has a live row there — deleted, or simply
--    never existing — still counts (toward Unmapped), exactly matching `buildLifeAreaIndex`'s own
--    "map lookup on an absent key returns null" fallback, not a special-cased branch that could
--    diverge from it.
-- 5. **An archived Life Area's Sessions/Goals are excluded entirely, matching
--    `GetLifeBalanceUseCase`'s own `filterNot { it.archived }`** — `life_balance_sessions` joins
--    `life_areas` and drops rows whose Life Area is archived (Unmapped, having no Life Area row
--    to begin with, is unaffected); `life_balance_goal_counts` filters the same way at its own
--    `life_areas` source.
--
-- **Disclosed scope limitation**: `life_balance_weekly`/`monthly`/`yearly` are session-driven
-- (grouped from `life_balance_sessions`, the same shape `activity_stats_weekly` already uses),
-- NOT Life-Area-driven — a Life Area with zero qualifying Sessions in a given period produces no
-- row in these views for that period, the same way a zero-Session source produces no row in
-- `activity_stats_weekly`. "Every active Life Area gets an entry this period, including an
-- explicit null/zero one" is a `:domain`-side (`GetLifeBalanceUseCase`) contract — it iterates
-- `life_areas` directly and calls `balanceFrom` for every one of them regardless of whether these
-- views have a matching row — not a property these raw period views provide on their own. A
-- future direct-SQL consumer wanting that guarantee must drive `FROM life_areas`, `LEFT JOIN`
-- this view, the same way the Kotlin side does. `life_balance_goal_counts`, not being
-- period-bucketed, has no such limitation — it already drives `FROM life_areas` below.

-- ---------------------------------------------------------------------------
-- source_life_area — resolves each polymorphic Session source to its own Life Area. A Habit
-- with no `activity_id`, or whose Activity has no `life_area_id`, resolves to `null` — the same
-- "Unmapped" case `:domain`'s index produces, not a separate branch here.
-- ---------------------------------------------------------------------------
create or replace view source_life_area with (security_invoker = true) as
select 'activity'::executable_kind as source_type, a.id as source_id, a.user_id, a.life_area_id
from activities a
where a.deleted_at is null
union all
select 'habit'::executable_kind as source_type, h.id as source_id, h.user_id, act.life_area_id
from habits h
left join activities act on act.id = h.activity_id and act.deleted_at is null
where h.deleted_at is null
union all
select 'task'::executable_kind as source_type, t.id as source_id, t.user_id, t.life_area_id
from tasks t
where t.deleted_at is null;

-- ---------------------------------------------------------------------------
-- life_balance_sessions — one row per qualifying Session, already resolved to its Life Area
-- (`null` = Unmapped) and its own `duration_minutes`-metric reading (`null` when this Session
-- never recorded one — CALCULATION_ENGINE.md's own "never a false zero" rule, same as every
-- other formula in this engine). A Session attributed to an archived Life Area is excluded
-- entirely, matching `GetLifeBalanceUseCase`'s own archived-Life-Area exclusion.
-- ---------------------------------------------------------------------------
create or replace view life_balance_sessions with (security_invoker = true) as
select
  s.id as session_id,
  s.user_id,
  sla.life_area_id,
  s.date,
  s.status,
  (
    select sum(smv.actual_value)
    from session_metric_values smv
    join metrics m on m.id = smv.metric_id
    where smv.session_id = s.id and smv.deleted_at is null and m.key = 'duration_minutes'
  ) as duration_minutes
from sessions s
left join source_life_area sla
  on sla.source_type = s.source_type and sla.source_id = s.source_id and sla.user_id = s.user_id
left join life_areas la on la.id = sla.life_area_id
where s.deleted_at is null and la.archived is not true;

-- ---------------------------------------------------------------------------
-- life_balance_weekly/monthly/yearly — per Life Area (or Unmapped), per period: Attention
-- (summed duration_minutes readings, null when none this period), session count (CANCELLED
-- excluded, matching execution_rate's own denominator rule), and Execution (mean of each
-- qualifying Session's own rate_percent — reused unchanged from 0004's execution_rate view,
-- never re-derived as a second "Execution" formula for this screen alone). Session-driven, not
-- Life-Area-driven — see this file's own header for the disclosed scope limitation that follows.
-- ---------------------------------------------------------------------------
create or replace view life_balance_weekly with (security_invoker = true) as
select
  lbs.user_id,
  lbs.life_area_id,
  date_trunc('week', lbs.date)::date as period_start,
  sum(lbs.duration_minutes) as attention_minutes,
  count(distinct lbs.session_id) filter (where lbs.status != 'cancelled') as session_count,
  avg(er.rate_percent) as execution_rate
from life_balance_sessions lbs
left join execution_rate er on er.session_id = lbs.session_id
group by lbs.user_id, lbs.life_area_id, date_trunc('week', lbs.date);

create or replace view life_balance_monthly with (security_invoker = true) as
select
  lbs.user_id,
  lbs.life_area_id,
  date_trunc('month', lbs.date)::date as period_start,
  sum(lbs.duration_minutes) as attention_minutes,
  count(distinct lbs.session_id) filter (where lbs.status != 'cancelled') as session_count,
  avg(er.rate_percent) as execution_rate
from life_balance_sessions lbs
left join execution_rate er on er.session_id = lbs.session_id
group by lbs.user_id, lbs.life_area_id, date_trunc('month', lbs.date);

create or replace view life_balance_yearly with (security_invoker = true) as
select
  lbs.user_id,
  lbs.life_area_id,
  date_trunc('year', lbs.date)::date as period_start,
  sum(lbs.duration_minutes) as attention_minutes,
  count(distinct lbs.session_id) filter (where lbs.status != 'cancelled') as session_count,
  avg(er.rate_percent) as execution_rate
from life_balance_sessions lbs
left join execution_rate er on er.session_id = lbs.session_id
group by lbs.user_id, lbs.life_area_id, date_trunc('year', lbs.date);

-- ---------------------------------------------------------------------------
-- life_balance_goal_counts — Goal Progress, mirroring `GoalCountsByStatus` exactly: "goals
-- progressing" (active) over "goals total" (active+paused+completed, archived excluded) per
-- Life Area. Entity-driven (`FROM life_areas`, `LEFT JOIN goals`), the same shape `goal_progress`
-- (0004) already uses — every non-archived Life Area gets a row, 0/0 when it has no Goals at
-- all, never a missing row a caller could mistake for "this Life Area doesn't exist."
-- ---------------------------------------------------------------------------
create or replace view life_balance_goal_counts with (security_invoker = true) as
select
  la.user_id,
  la.id as life_area_id,
  count(g.id) filter (where g.status = 'active') as goals_progressing,
  count(g.id) filter (where g.status in ('active', 'paused', 'completed')) as goals_total
from life_areas la
left join goals g on g.life_area_id = la.id and g.deleted_at is null
where la.archived is not true
group by la.user_id, la.id;
