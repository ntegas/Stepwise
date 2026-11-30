-- Stepwise Phase 2 schema — Life Balance's views (DEV-022, /ROADMAP.md, a checkpoint).
--
-- CALCULATION_ENGINE.md's "Life Balance" section is the binding specification; see it for the
-- full reasoning behind every formula below. Three things carried over from that document,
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
-- 3. **No `SECURITY DEFINER`, no elevated privilege** — the same reasoning 0004's own header
--    states: `activities_check_ownership`-class constraints and plain RLS on `sessions`/
--    `activities`/`habits`/`tasks`/`life_areas` are sufficient for every join below to only ever
--    touch the querying user's own rows.

-- ---------------------------------------------------------------------------
-- source_life_area — resolves each polymorphic Session source to its own Life Area. A Habit
-- with no `activity_id`, or whose Activity has no `life_area_id`, resolves to `null` — the same
-- "Unmapped" case `:domain`'s index produces, not a separate branch here.
-- ---------------------------------------------------------------------------
create or replace view source_life_area as
select 'activity'::executable_kind as source_type, a.id as source_id, a.user_id, a.life_area_id
from activities a
union all
select 'habit'::executable_kind as source_type, h.id as source_id, h.user_id, act.life_area_id
from habits h
left join activities act on act.id = h.activity_id
union all
select 'task'::executable_kind as source_type, t.id as source_id, t.user_id, t.life_area_id
from tasks t;

-- ---------------------------------------------------------------------------
-- life_balance_sessions — one row per qualifying Session, already resolved to its Life Area
-- (`null` = Unmapped) and its own `duration_minutes`-metric reading (`null` when this Session
-- never recorded one — CALCULATION_ENGINE.md's own "never a false zero" rule, same as every
-- other formula in this engine).
-- ---------------------------------------------------------------------------
create or replace view life_balance_sessions as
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
join source_life_area sla on sla.source_type = s.source_type and sla.source_id = s.source_id
where s.deleted_at is null;

-- ---------------------------------------------------------------------------
-- life_balance_weekly/monthly/yearly — per Life Area (or Unmapped), per period: Attention
-- (summed duration_minutes readings, null when none this period), session count (CANCELLED
-- excluded, matching execution_rate's own denominator rule), and Execution (mean of each
-- qualifying Session's own rate_percent — reused unchanged from 0004's execution_rate view,
-- never re-derived as a second "Execution" formula for this screen alone).
-- ---------------------------------------------------------------------------
create or replace view life_balance_weekly as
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

create or replace view life_balance_monthly as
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

create or replace view life_balance_yearly as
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
-- life_balance_goal_counts — Goal Progress, reused from 0004's own goal_progress/goals join
-- rather than re-derived: "goals progressing" (active) over "goals total" (active+paused+
-- completed, archived excluded) per Life Area, matching `GoalCountsByStatus` exactly.
-- ---------------------------------------------------------------------------
create or replace view life_balance_goal_counts as
select
  g.user_id,
  g.life_area_id,
  count(*) filter (where g.status = 'active') as goals_progressing,
  count(*) filter (where g.status in ('active', 'paused', 'completed')) as goals_total
from goals g
where g.deleted_at is null and g.life_area_id is not null
group by g.user_id, g.life_area_id;
