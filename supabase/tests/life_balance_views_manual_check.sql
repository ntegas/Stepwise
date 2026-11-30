-- Manual local verification for 0006_life_balance_views.sql (DEV-022) - seeds one representative
-- scenario per source-attribution/attention-null/Unmapped/Goal-count branch and asserts
-- life_balance_sessions/life_balance_weekly/life_balance_goal_counts's output against
-- CALCULATION_ENGINE.md's own "Life Balance" formulas by hand, the same class of real-but-not-
-- independent verification /supabase/tests/README.md already documents for DEV-019/DEV-020. Not
-- wired into CI (no Postgres available there) - run locally when this file or 0006 changes.
-- Apply after 0002, 0003, 0004, 0005, and 0006, in that order, to the same database.
set client_min_messages to warning;

insert into auth.users (id, email) values ('33333333-3333-3333-3333-333333333333', 'u3@example.com');

insert into life_areas (id, user_id, name) values
  ('00000000-0000-0000-0000-00000000a101', '33333333-3333-3333-3333-333333333333', 'Health'),
  ('00000000-0000-0000-0000-00000000a102', '33333333-3333-3333-3333-333333333333', 'Sport');

-- Health gets three sources (two Activities plus a Habit resolved via its own linked Activity),
-- mirroring GetLifeBalanceUseCaseTest's "attentionMinutes sums duration readings across every
-- source mapped to the same area" and "a Habit's Life Area is resolved via its linked Activity" -
-- the two cases source_life_area's own UNION ALL exists to cover.
insert into activities (id, user_id, life_area_id, title) values
  ('00000000-0000-0000-0000-00000000b101', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Boxing'),
  ('00000000-0000-0000-0000-00000000b102', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Running'),
  ('00000000-0000-0000-0000-00000000b103', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Gym'),
  -- Sport's only source never logs a duration_minutes reading - the "session counts toward
  -- sessionCount but not attentionMinutes" case.
  ('00000000-0000-0000-0000-00000000b104', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a102', 'Cycling'),
  -- No life_area_id at all - the Unmapped bucket.
  ('00000000-0000-0000-0000-00000000b105', '33333333-3333-3333-3333-333333333333',
   null, 'Reading');

insert into habits (id, user_id, activity_id, title, target_value, metric_id)
select '00000000-0000-0000-0000-00000000b106'::uuid, '33333333-3333-3333-3333-333333333333',
       '00000000-0000-0000-0000-00000000b103'::uuid, 'Go to gym', 3, id
from metrics where key = 'duration_minutes';

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e101', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b101', current_date, 'done', 'evt-lb-1'),
  ('00000000-0000-0000-0000-00000000e102', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b102', current_date, 'done', 'evt-lb-2'),
  ('00000000-0000-0000-0000-00000000e103', '33333333-3333-3333-3333-333333333333', 'habit',
   '00000000-0000-0000-0000-00000000b106', current_date, 'done', 'evt-lb-3'),
  ('00000000-0000-0000-0000-00000000e104', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b104', current_date, 'done', 'evt-lb-4'),
  ('00000000-0000-0000-0000-00000000e105', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b105', current_date, 'done', 'evt-lb-5');

-- Boxing 60min + Running 30min + Gym habit 45min = 135min total Attention for Health.
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f101'::uuid, '00000000-0000-0000-0000-00000000e101'::uuid, id, 60
from metrics where key = 'duration_minutes';
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f102'::uuid, '00000000-0000-0000-0000-00000000e102'::uuid, id, 30
from metrics where key = 'duration_minutes';
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f103'::uuid, '00000000-0000-0000-0000-00000000e103'::uuid, id, 45
from metrics where key = 'duration_minutes';
-- Cycling only logs distance_km this Session - no duration_minutes reading at all.
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f104'::uuid, '00000000-0000-0000-0000-00000000e104'::uuid, id, 12
from metrics where key = 'distance_km';
-- Reading (Unmapped) logs 15min.
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f105'::uuid, '00000000-0000-0000-0000-00000000e105'::uuid, id, 15
from metrics where key = 'duration_minutes';

-- Goal Progress: one active, one paused, one archived, all on Health - archived is excluded from
-- goals_total, matching GetLifePlanOverviewUseCase's own GoalCountsByStatus.
insert into goals (id, user_id, life_area_id, title, type, progress_mode, status) values
  ('00000000-0000-0000-0000-00000000c101', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Active goal', 'cumulative', 'milestones', 'active'),
  ('00000000-0000-0000-0000-00000000c102', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Paused goal', 'cumulative', 'milestones', 'paused'),
  ('00000000-0000-0000-0000-00000000c103', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Archived goal', 'cumulative', 'milestones', 'archived');

-- An ARCHIVED Life Area with its own Activity + Session (60min) - must be excluded entirely from
-- life_balance_weekly and life_balance_goal_counts, matching GetLifeBalanceUseCase's own
-- `filterNot { it.archived }` (GetLifeBalanceUseCaseTest's "an archived Life Area is excluded"
-- case, which this script's own first draft had no SQL-side equivalent for).
insert into life_areas (id, user_id, name, archived) values
  ('00000000-0000-0000-0000-00000000a103', '33333333-3333-3333-3333-333333333333', 'Old Hobby', true);
insert into activities (id, user_id, life_area_id, title) values
  ('00000000-0000-0000-0000-00000000b107', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a103', 'Painting');
insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e106', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b107', current_date, 'done', 'evt-lb-6');
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f106'::uuid, '00000000-0000-0000-0000-00000000e106'::uuid, id, 60
from metrics where key = 'duration_minutes';
insert into goals (id, user_id, life_area_id, title, type, progress_mode, status) values
  ('00000000-0000-0000-0000-00000000c104', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a103', 'Old hobby goal', 'cumulative', 'milestones', 'active');

-- An active Life Area with zero Sessions AND zero Goals - life_balance_goal_counts is
-- entity-driven (FROM life_areas), so this must still produce an explicit 0/0 row, never a
-- missing one a caller could mistake for "this Life Area doesn't exist" (the logic reviewer's
-- own finding: life_balance_weekly is session-driven like activity_stats_weekly and does NOT
-- get a row here for a zero-Session period - that is this file's own disclosed limitation, not
-- re-asserted below).
insert into life_areas (id, user_id, name) values
  ('00000000-0000-0000-0000-00000000a104', '33333333-3333-3333-3333-333333333333', 'Untouched');

-- A soft-deleted Activity with a Session still logged against it (30min) - must fall into
-- Unmapped (life_area_id null), the same "map lookup on an absent key returns null" fallback
-- `buildLifeAreaIndex` gives a deleted/unknown source, never its last-known Life Area forever.
insert into activities (id, user_id, life_area_id, title, deleted_at) values
  ('00000000-0000-0000-0000-00000000b108', '33333333-3333-3333-3333-333333333333',
   '00000000-0000-0000-0000-00000000a101', 'Deleted hobby', now());
insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('00000000-0000-0000-0000-00000000e107', '33333333-3333-3333-3333-333333333333', 'activity',
   '00000000-0000-0000-0000-00000000b108', current_date, 'done', 'evt-lb-7');
insert into session_metric_values (id, session_id, metric_id, actual_value)
select '00000000-0000-0000-0000-00000000f107'::uuid, '00000000-0000-0000-0000-00000000e107'::uuid, id, 30
from metrics where key = 'duration_minutes';

\echo '--- life_balance_weekly (expect: Health attn=135 count=3, Sport attn=NULL count=1, Unmapped attn=45 count=2, Old Hobby ABSENT) ---'
select life_area_id, attention_minutes, session_count, execution_rate
from life_balance_weekly
where user_id = '33333333-3333-3333-3333-333333333333'
order by life_area_id nulls last;

\echo '--- life_balance_goal_counts (expect: Health 1/2, Untouched 0/0, Old Hobby ABSENT (archived)) ---'
select life_area_id, goals_progressing, goals_total
from life_balance_goal_counts
where user_id = '33333333-3333-3333-3333-333333333333'
order by life_area_id;

do $$
declare
  v_num double precision;
  v_int int;
begin
  select attention_minutes into v_num from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a101';
  if v_num is distinct from 135.0 then
    raise exception 'Health attention_minutes mismatch: got %, expected 135.0', v_num;
  end if;

  select session_count into v_int from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a101';
  if v_int is distinct from 3 then
    raise exception 'Health session_count mismatch: got %, expected 3', v_int;
  end if;

  select attention_minutes into v_num from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a102';
  if v_num is not null then
    raise exception 'Sport attention_minutes mismatch: got %, expected NULL (no duration_minutes reading)', v_num;
  end if;

  select session_count into v_int from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a102';
  if v_int is distinct from 1 then
    raise exception 'Sport session_count mismatch: got %, expected 1', v_int;
  end if;

  -- Unmapped = Reading's 15min + the deleted Activity's 30min falling back to Unmapped, not
  -- vanishing and not staying pinned to Health forever.
  select attention_minutes into v_num from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333' and life_area_id is null;
  if v_num is distinct from 45.0 then
    raise exception 'Unmapped attention_minutes mismatch: got %, expected 45.0', v_num;
  end if;

  select session_count into v_int from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333' and life_area_id is null;
  if v_int is distinct from 2 then
    raise exception 'Unmapped session_count mismatch: got %, expected 2', v_int;
  end if;

  select goals_progressing into v_int from life_balance_goal_counts
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a101';
  if v_int is distinct from 1 then
    raise exception 'Health goals_progressing mismatch: got %, expected 1', v_int;
  end if;

  select goals_total into v_int from life_balance_goal_counts
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a101';
  if v_int is distinct from 2 then
    raise exception 'Health goals_total mismatch: got %, expected 2 (archived excluded)', v_int;
  end if;

  -- Archived Life Area ("Old Hobby") must be entirely absent from both views, not present with
  -- zero/null values - GetLifeBalanceUseCase drops it from the result list, not from its numbers.
  if exists (
    select 1 from life_balance_weekly
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a103'
  ) then
    raise exception 'Archived Life Area (Old Hobby) should be absent from life_balance_weekly';
  end if;

  if exists (
    select 1 from life_balance_goal_counts
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a103'
  ) then
    raise exception 'Archived Life Area (Old Hobby) should be absent from life_balance_goal_counts';
  end if;

  -- An active Life Area with zero Goals still gets an explicit 0/0 row (entity-driven, not
  -- session/goal-driven) - a missing row would be indistinguishable from "doesn't exist."
  select goals_progressing into v_int from life_balance_goal_counts
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a104';
  if v_int is distinct from 0 then
    raise exception 'Untouched Life Area goals_progressing mismatch: got %, expected 0', v_int;
  end if;

  select goals_total into v_int from life_balance_goal_counts
    where user_id = '33333333-3333-3333-3333-333333333333'
      and life_area_id = '00000000-0000-0000-0000-00000000a104';
  if v_int is distinct from 0 then
    raise exception 'Untouched Life Area goals_total mismatch: got %, expected 0', v_int;
  end if;

  raise notice 'All assertions passed';
end $$;
