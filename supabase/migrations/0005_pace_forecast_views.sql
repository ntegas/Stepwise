-- Stepwise Phase 2 schema — Pace & Forecast views (DEV-020, /ROADMAP.md).
--
-- `0002_canonical_schema.sql`'s own header anticipated `goal_pace`/`goal_forecast` (its own
-- `DROP VIEW IF EXISTS` list names both) and attributed them to "DEV-019 (Progress Calculation
-- Engine)" — ROADMAP.md's own task split puts Pace/Forecast under DEV-020 specifically, a
-- separate task from DEV-019's Goal Progress/Execution Rate/Activity stats. That comment is
-- simply imprecise about which exact DEV number owns these two views, not a real conflict: both
-- DEV-019's own CALCULATION_ENGINE.md ("Explicitly out of scope for this task... Pace/Forecast —
-- DEV-020") and ROADMAP.md agree these views belong here, in DEV-020's own migration.
--
-- See `CALCULATION_ENGINE.md`'s "Pace & Forecast" section for the full formula derivation this
-- file mirrors exactly - the same five explicit states (`not_applicable`/`already_reached`/
-- `no_history_yet`/`deadline_passed`/`on_track`), computed once in `goal_pace_forecast_state`
-- below, then projected into the two public views `0002`'s header named. Computing the branching
-- logic once and projecting it twice (rather than reimplementing the same CASE chain in both
-- `goal_pace` and `goal_forecast` independently) avoids exactly the kind of two-implementations-
-- can-drift risk DEV-019's own logic reviewer caught in the activity-stats views.
--
-- No SECURITY DEFINER - same reasoning as 0004_calculation_views.sql: plain RLS on `goals` (and
-- `goal_progress`'s own already-RLS'd join beneath it) is sufficient, now that every view below
-- also declares `WITH (security_invoker = true)` - see 0004's own header for why that part of
-- the claim was false without it (retroactive fix, DEV-022's checkpoint security review).
--
-- One disclosed parity gap: the Kotlin side (`:core:calculation`'s `paceForecast`) takes an
-- explicit `today`/`createdOn` computed in the *caller's* chosen `TimeZone` (the user's own
-- device zone, via `Clock.todayIn(timeZone)`), while this view has no notion of "the querying
-- user's device timezone" - a server-side view can only anchor to one civil-date convention, so
-- it uses UTC (`now() at time zone 'UTC'`) for "today" and for `goals.created_at`'s date. A Goal
-- whose owner is far from UTC could see its day boundary (and therefore `remaining`/pace figures
-- right at a day transition) differ by up to a day between the app's own local computation and
-- this view - tracked as VERIFICATION DEBT, the same class of disclosed gap as DEV-019's own
-- FREQUENCY-mode SQL exclusion, not silently assumed identical.

create or replace view goal_pace_forecast_state with (security_invoker = true) as
with base as (
  select
    g.id as goal_id,
    g.user_id,
    g.progress_mode,
    g.status,
    g.target_value,
    g.deadline,
    (g.created_at at time zone 'UTC')::date as created_on,
    gp.current_value,
    (now() at time zone 'UTC')::date as today
  from goals g
  join goal_progress gp on gp.goal_id = g.id
  where g.deleted_at is null
),
eligibility as (
  select
    *,
    (
      status = 'active'
      and progress_mode in ('metric', 'target_value')
      and target_value is not null
      and deadline is not null
    ) as is_eligible
  from base
),
figures as (
  select
    *,
    coalesce(current_value, 0.0) as current_value_or_zero,
    target_value - coalesce(current_value, 0.0) as remaining_raw,
    deadline - today as days_until_deadline,
    today - created_on as days_since_start
  from eligibility
),
pace as (
  select
    *,
    case
      when days_since_start > 0 and current_value_or_zero > 0.0
        then current_value_or_zero / (days_since_start / 7.0)
      else null
    end as current_pace_per_week
  from figures
),
state as (
  select
    *,
    case
      when not is_eligible then 'not_applicable'
      when remaining_raw <= 0.0 then 'already_reached'
      when days_until_deadline <= 0 then 'deadline_passed'
      when current_pace_per_week is null or current_pace_per_week <= 0.0 then 'no_history_yet'
      else 'on_track'
    end as state
  from pace
),
on_track_figures as (
  select
    *,
    case
      when state = 'on_track' then remaining_raw / (days_until_deadline / 7.0)
      else null
    end as required_pace_per_week
  from state
),
forecast_figures as (
  select
    *,
    case
      when state = 'on_track'
        then today + (ceil((remaining_raw / current_pace_per_week) * 7))::int
      else null
    end as estimated_completion
  from on_track_figures
)
select
  goal_id,
  user_id,
  state,
  case when state in ('deadline_passed', 'on_track') then remaining_raw else null end as remaining,
  required_pace_per_week,
  case when state in ('deadline_passed', 'on_track') then current_pace_per_week else null end as current_pace_per_week,
  case
    when state = 'on_track' and current_pace_per_week >= required_pace_per_week then 'ahead'
    when state = 'on_track' then 'behind'
    else null
  end as pace_status,
  case
    when state = 'on_track' then current_pace_per_week - required_pace_per_week
    else null
  end as pace_delta_per_week,
  estimated_completion,
  case
    when state = 'on_track' then deadline - estimated_completion
    else null
  end as days_ahead_of_deadline
from forecast_figures;

-- ---------------------------------------------------------------------------
-- goal_pace - the "where do I stand" half (CALCULATION_ENGINE.md's remaining/requiredPace/
-- currentPace/status/paceDelta). `state` is always present, even when every numeric column is
-- NULL for a `not_applicable`/`already_reached`/`no_history_yet` Goal - the same "an explicit
-- state, never a bare null a caller could misread as a zero" rule the Kotlin sealed result follows.
-- ---------------------------------------------------------------------------
create or replace view goal_pace with (security_invoker = true) as
select
  goal_id,
  user_id,
  state,
  remaining,
  required_pace_per_week,
  current_pace_per_week,
  pace_status,
  pace_delta_per_week
from goal_pace_forecast_state;

-- ---------------------------------------------------------------------------
-- goal_forecast - the "when will I finish" half. estimated_completion/days_ahead_of_deadline are
-- only ever non-null in the `on_track` state - every other state has nothing to forecast.
-- ---------------------------------------------------------------------------
create or replace view goal_forecast with (security_invoker = true) as
select
  goal_id,
  user_id,
  state,
  estimated_completion,
  days_ahead_of_deadline
from goal_pace_forecast_state;
