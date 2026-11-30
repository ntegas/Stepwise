-- Manual local verification for 0005_pace_forecast_views.sql (DEV-020) - seeds one representative
-- Goal per PaceForecastResult state and asserts goal_pace/goal_forecast's output against
-- CALCULATION_ENGINE.md's own formulas by hand, the same class of real-but-not-independent
-- verification /supabase/tests/README.md already documents for DEV-007/008/019. Not wired into
-- CI (no Postgres available there) - run locally when this file or 0005 changes. Apply after
-- 0002, 0003, 0004, and 0005, in that order, to the same database.
set client_min_messages to warning;

insert into auth.users (id, email) values ('22222222-2222-2222-2222-222222222222', 'u2@example.com');

-- Each Goal below gets its OWN Activity - goal_progress's METRIC branch sums every Session
-- linked to a source via goal_activity_links, and Activity<->Goal is many-to-many (the same
-- Activity can feed several Goals), so sharing one Activity across these test Goals would sum
-- every other Goal's own Sessions into each one's currentValue too. DEV-019's own manual check
-- script hit this exact same shape of mistake once already (the fan-out regression case there).
insert into activities (id, user_id, title) values
  ('00000000-0000-0000-0000-00000000b001', '22222222-2222-2222-2222-222222222222', 'Boxing (ahead)'),
  ('00000000-0000-0000-0000-00000000b002', '22222222-2222-2222-2222-222222222222', 'Boxing (behind)'),
  ('00000000-0000-0000-0000-00000000b003', '22222222-2222-2222-2222-222222222222', 'Boxing (reached)'),
  ('00000000-0000-0000-0000-00000000b005', '22222222-2222-2222-2222-222222222222', 'Boxing (overdue)');

-- ON_TRACK, AHEAD: targetValue=100, currentValue=72 -> remaining=28. Deadline 98 days away
-- (14 weeks) -> requiredPace=2.0/week. Created 168 days ago (24 weeks) -> currentPace=3.0/week.
-- Reproduces CALCULATION_ENGINE.md's PRODUCT_CANON §48 worked-example test exactly.
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c001', '22222222-2222-2222-2222-222222222222',
        'Ahead goal', 'cumulative', 'metric', 100, current_date + interval '98 days', 'active',
        now() - interval '168 days');

insert into goal_activity_links (id, source_type, source_id, goal_id, metric_id)
select '00000000-0000-0000-0000-00000000d001'::uuid, 'activity'::progress_source_kind,
       '00000000-0000-0000-0000-00000000b001'::uuid, '00000000-0000-0000-0000-00000000c001'::uuid, id
from metrics where key = 'duration_minutes';

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e001', '22222222-2222-2222-2222-222222222222', 'activity',
   '00000000-0000-0000-0000-00000000b001', current_date, 'done', 'evt-pace-1');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f001'::uuid, '00000000-0000-0000-0000-00000000e001'::uuid, id, 72
from metrics where key = 'duration_minutes';

-- ON_TRACK, BEHIND: targetValue=100, currentValue=50 -> remaining=50. Deadline 70 days away
-- (10 weeks) -> requiredPace=5.0/week. Created 140 days ago (20 weeks) -> currentPace=2.5/week.
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c002', '22222222-2222-2222-2222-222222222222',
        'Behind goal', 'cumulative', 'metric', 100, current_date + interval '70 days', 'active',
        now() - interval '140 days');

insert into goal_activity_links (id, source_type, source_id, goal_id, metric_id)
select '00000000-0000-0000-0000-00000000d002'::uuid, 'activity'::progress_source_kind,
       '00000000-0000-0000-0000-00000000b002'::uuid, '00000000-0000-0000-0000-00000000c002'::uuid, id
from metrics where key = 'duration_minutes';

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e002', '22222222-2222-2222-2222-222222222222', 'activity',
   '00000000-0000-0000-0000-00000000b002', current_date, 'done', 'evt-pace-2');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f002'::uuid, '00000000-0000-0000-0000-00000000e002'::uuid, id, 50
from metrics where key = 'duration_minutes';

-- ALREADY_REACHED: currentValue (120) already exceeds targetValue (100).
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c003', '22222222-2222-2222-2222-222222222222',
        'Reached goal', 'cumulative', 'metric', 100, current_date + interval '30 days', 'active',
        now() - interval '60 days');

insert into goal_activity_links (id, source_type, source_id, goal_id, metric_id)
select '00000000-0000-0000-0000-00000000d003'::uuid, 'activity'::progress_source_kind,
       '00000000-0000-0000-0000-00000000b003'::uuid, '00000000-0000-0000-0000-00000000c003'::uuid, id
from metrics where key = 'duration_minutes';

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e003', '22222222-2222-2222-2222-222222222222', 'activity',
   '00000000-0000-0000-0000-00000000b003', current_date, 'done', 'evt-pace-3');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f003'::uuid, '00000000-0000-0000-0000-00000000e003'::uuid, id, 120
from metrics where key = 'duration_minutes';

-- NO_HISTORY_YET: a deadline in the future, but zero logged progress (no Session at all).
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c004', '22222222-2222-2222-2222-222222222222',
        'No history goal', 'cumulative', 'metric', 100, current_date + interval '98 days', 'active',
        now() - interval '168 days');

-- DEADLINE_PASSED: remaining > 0, but the deadline is 10 days in the past.
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c005', '22222222-2222-2222-2222-222222222222',
        'Overdue goal', 'cumulative', 'metric', 100, current_date - interval '10 days', 'active',
        now() - interval '168 days');

insert into goal_activity_links (id, source_type, source_id, goal_id, metric_id)
select '00000000-0000-0000-0000-00000000d005'::uuid, 'activity'::progress_source_kind,
       '00000000-0000-0000-0000-00000000b005'::uuid, '00000000-0000-0000-0000-00000000c005'::uuid, id
from metrics where key = 'duration_minutes';

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e005', '22222222-2222-2222-2222-222222222222', 'activity',
   '00000000-0000-0000-0000-00000000b005', current_date, 'done', 'evt-pace-5');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f005'::uuid, '00000000-0000-0000-0000-00000000e005'::uuid, id, 72
from metrics where key = 'duration_minutes';

-- NOT_APPLICABLE: a FREQUENCY-mode Goal - wrong progress_mode for Pace/Forecast regardless of
-- having both a target_value and a deadline.
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status)
values ('00000000-0000-0000-0000-00000000c006', '22222222-2222-2222-2222-222222222222',
        'Frequency goal', 'frequency', 'frequency', 3, current_date + interval '30 days', 'active');

-- NOT_APPLICABLE: a PAUSED Goal, otherwise eligible.
insert into goals (id, user_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('00000000-0000-0000-0000-00000000c007', '22222222-2222-2222-2222-222222222222',
        'Paused goal', 'cumulative', 'metric', 100, current_date + interval '98 days', 'paused',
        now() - interval '168 days');

\echo '--- goal_pace (expect: c001=on_track/ahead, c002=on_track/behind, c003=already_reached, c004=no_history_yet, c005=deadline_passed, c006/c007=not_applicable) ---'
select goal_id, state, remaining, required_pace_per_week, current_pace_per_week, pace_status, pace_delta_per_week
from goal_pace
where goal_id in (
  '00000000-0000-0000-0000-00000000c001', '00000000-0000-0000-0000-00000000c002',
  '00000000-0000-0000-0000-00000000c003', '00000000-0000-0000-0000-00000000c004',
  '00000000-0000-0000-0000-00000000c005', '00000000-0000-0000-0000-00000000c006',
  '00000000-0000-0000-0000-00000000c007'
)
order by goal_id;

\echo '--- goal_forecast for the Ahead goal (expect estimated_completion ~66 days out, days_ahead_of_deadline=32) ---'
select state, estimated_completion, days_ahead_of_deadline
from goal_forecast
where goal_id = '00000000-0000-0000-0000-00000000c001';

do $$
declare
  v_state text;
  v_num double precision;
  v_int int;
begin
  select state, remaining, required_pace_per_week, current_pace_per_week, pace_delta_per_week
    into v_state
    from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_state is distinct from 'on_track' then
    raise exception 'Ahead goal state mismatch: got %, expected on_track', v_state;
  end if;

  select remaining into v_num from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_num is distinct from 28.0 then raise exception 'Ahead goal remaining mismatch: got %, expected 28.0', v_num; end if;

  select required_pace_per_week into v_num from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_num is distinct from 2.0 then raise exception 'Ahead goal requiredPace mismatch: got %, expected 2.0', v_num; end if;

  select current_pace_per_week into v_num from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_num is distinct from 3.0 then raise exception 'Ahead goal currentPace mismatch: got %, expected 3.0', v_num; end if;

  select pace_status into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_state is distinct from 'ahead' then raise exception 'Ahead goal pace_status mismatch: got %, expected ahead', v_state; end if;

  select days_ahead_of_deadline into v_int from goal_forecast where goal_id = '00000000-0000-0000-0000-00000000c001';
  if v_int is distinct from 32 then raise exception 'Ahead goal days_ahead_of_deadline mismatch: got %, expected 32', v_int; end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c002';
  if v_state is distinct from 'on_track' then raise exception 'Behind goal state mismatch: got %, expected on_track', v_state; end if;

  select pace_status into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c002';
  if v_state is distinct from 'behind' then raise exception 'Behind goal pace_status mismatch: got %, expected behind', v_state; end if;

  select pace_delta_per_week into v_num from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c002';
  if abs(v_num - (-2.5)) > 0.0001 then raise exception 'Behind goal pace_delta mismatch: got %, expected -2.5', v_num; end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c003';
  if v_state is distinct from 'already_reached' then
    raise exception 'Reached goal state mismatch: got %, expected already_reached', v_state;
  end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c004';
  if v_state is distinct from 'no_history_yet' then
    raise exception 'No-history goal state mismatch: got %, expected no_history_yet', v_state;
  end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c005';
  if v_state is distinct from 'deadline_passed' then
    raise exception 'Overdue goal state mismatch: got %, expected deadline_passed', v_state;
  end if;

  select current_pace_per_week into v_num from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c005';
  if v_num is distinct from 3.0 then
    raise exception 'Overdue goal currentPace mismatch: got %, expected 3.0 (context, not a forecast)', v_num;
  end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c006';
  if v_state is distinct from 'not_applicable' then
    raise exception 'FREQUENCY goal state mismatch: got %, expected not_applicable', v_state;
  end if;

  select state into v_state from goal_pace where goal_id = '00000000-0000-0000-0000-00000000c007';
  if v_state is distinct from 'not_applicable' then
    raise exception 'PAUSED goal state mismatch: got %, expected not_applicable', v_state;
  end if;

  raise notice 'All assertions passed';
end $$;
