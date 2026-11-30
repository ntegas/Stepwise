-- Adversarial RLS test for every calculation-engine view across 0004/0005/0006 - the gap all
-- three DEV-022 checkpoint reviewers (security/adversarial/architecture) independently flagged:
-- `calculation_views_manual_check.sql`/`pace_forecast_views_manual_check.sql`/
-- `life_balance_views_manual_check.sql` each run as the migration role and check formula
-- correctness only, never whether a non-owner role sees another user's rows through these views.
--
-- The underlying risk this closes: a plain Postgres view (no `security_invoker = true`) runs
-- its query AS THE VIEW'S OWNER, not the querying role - RLS on the underlying tables is then
-- bypassed entirely regardless of how correct those policies are. This is a Postgres-wide trap
-- (Supabase's own Database Linter has a named rule for it, "Security Definer View"), not
-- specific to this schema. `security_invoker = true` was added to every view in 0004/0005/0006
-- at this same checkpoint's security review - this file is the proof that fix actually works,
-- run as `app_user` (no superuser/BYPASSRLS, no table/view ownership), the one role in this
-- harness that isn't exempt from RLS.
--
-- IMPORTANT — per /docs/security/AI_CODE_SECURITY.md, a clean run of this file is real evidence
-- the fix holds under the cases tested here; it is not, by itself, the independent review S3
-- work requires, since the same AI wrote both the fix and this test.
--
-- Run after applying 0002, 0003, 0004, 0005, and 0006, in that order, to the same database.
set client_min_messages to warning;

create or replace function assert_zero_rows(actual bigint, label text) returns void
language plpgsql as $$
begin
  if actual is distinct from 0 then
    raise exception 'ASSERTION FAILED (%): expected 0 rows visible to the other user, got %', label, actual;
  end if;
  raise notice 'ok - %', label;
end;
$$;

grant usage on schema public, auth to app_user;
grant select, insert on all tables in schema public to app_user;
grant select, insert on auth.users to app_user;

insert into auth.users (id, email) values
  ('44444444-4444-4444-4444-444444444444', 'rls-a@test'),
  ('55555555-5555-5555-5555-555555555555', 'rls-b@test');

set role app_user;

\echo '--- Setup: User A seeds one row per view-backing table ---'
select set_config('request.jwt.claim.sub', '44444444-4444-4444-4444-444444444444', false);

insert into life_areas (id, user_id, name) values
  ('a1000000-0000-0000-0000-000000000001', '44444444-4444-4444-4444-444444444444', 'A Health');

insert into activities (id, user_id, life_area_id, title) values
  ('a1000000-0000-0000-0000-000000000002', '44444444-4444-4444-4444-444444444444',
   'a1000000-0000-0000-0000-000000000001', 'A Boxing');

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('a1000000-0000-0000-0000-000000000003', '44444444-4444-4444-4444-444444444444', 'activity',
   'a1000000-0000-0000-0000-000000000002', current_date, 'done', 'evt-rls-a');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select 'a1000000-0000-0000-0000-000000000004'::uuid, 'a1000000-0000-0000-0000-000000000003'::uuid, id, 60
from metrics where key = 'duration_minutes';

insert into goals (id, user_id, life_area_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('a1000000-0000-0000-0000-000000000005', '44444444-4444-4444-4444-444444444444',
        'a1000000-0000-0000-0000-000000000001', 'A Goal', 'cumulative', 'metric', 100,
        current_date + interval '90 days', 'active', now() - interval '30 days');

\echo '--- Setup: User B seeds the same shape, same relative ids, different user ---'
select set_config('request.jwt.claim.sub', '55555555-5555-5555-5555-555555555555', false);

insert into life_areas (id, user_id, name) values
  ('b1000000-0000-0000-0000-000000000001', '55555555-5555-5555-5555-555555555555', 'B Health');

insert into activities (id, user_id, life_area_id, title) values
  ('b1000000-0000-0000-0000-000000000002', '55555555-5555-5555-5555-555555555555',
   'b1000000-0000-0000-0000-000000000001', 'B Boxing');

insert into sessions (id, user_id, source_type, source_id, date, status, client_event_id) values
  ('b1000000-0000-0000-0000-000000000003', '55555555-5555-5555-5555-555555555555', 'activity',
   'b1000000-0000-0000-0000-000000000002', current_date, 'done', 'evt-rls-b');

insert into session_metric_values (id, session_id, metric_id, actual_value)
select 'b1000000-0000-0000-0000-000000000004'::uuid, 'b1000000-0000-0000-0000-000000000003'::uuid, id, 90
from metrics where key = 'duration_minutes';

insert into goals (id, user_id, life_area_id, title, type, progress_mode, target_value, deadline, status, created_at)
values ('b1000000-0000-0000-0000-000000000005', '55555555-5555-5555-5555-555555555555',
        'b1000000-0000-0000-0000-000000000001', 'B Goal', 'cumulative', 'metric', 100,
        current_date + interval '90 days', 'active', now() - interval '30 days');

\echo '--- As User A, querying every calculation view with NO user_id filter - expect zero of Bs rows ---'
select set_config('request.jwt.claim.sub', '44444444-4444-4444-4444-444444444444', false);

do $$
begin
  perform assert_zero_rows(
    (select count(*) from execution_rate where user_id = '55555555-5555-5555-5555-555555555555'),
    'execution_rate hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from goal_progress where user_id = '55555555-5555-5555-5555-555555555555'),
    'goal_progress hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from activity_stats_weekly where user_id = '55555555-5555-5555-5555-555555555555'),
    'activity_stats_weekly hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from activity_stats_lifetime where user_id = '55555555-5555-5555-5555-555555555555'),
    'activity_stats_lifetime hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from goal_pace where goal_id = 'b1000000-0000-0000-0000-000000000005'),
    'goal_pace hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from goal_forecast where goal_id = 'b1000000-0000-0000-0000-000000000005'),
    'goal_forecast hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from source_life_area where user_id = '55555555-5555-5555-5555-555555555555'),
    'source_life_area hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from life_balance_sessions where user_id = '55555555-5555-5555-5555-555555555555'),
    'life_balance_sessions hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from life_balance_weekly where user_id = '55555555-5555-5555-5555-555555555555'),
    'life_balance_weekly hides User B'
  );
  perform assert_zero_rows(
    (select count(*) from life_balance_goal_counts where user_id = '55555555-5555-5555-5555-555555555555'),
    'life_balance_goal_counts hides User B'
  );

  -- And the flip side - User A's own rows are genuinely visible (a view that hid everyone,
  -- including the querying user, would pass every check above for the wrong reason).
  if (select count(*) from life_balance_weekly where user_id = '44444444-4444-4444-4444-444444444444') = 0 then
    raise exception 'life_balance_weekly hid User A''s own rows too - views are not just broken, empty';
  end if;
  if (select count(*) from goal_pace where goal_id = 'a1000000-0000-0000-0000-000000000005') = 0 then
    raise exception 'goal_pace hid User A''s own rows too - views are not just broken, empty';
  end if;

  raise notice 'All assertions passed';
end $$;
