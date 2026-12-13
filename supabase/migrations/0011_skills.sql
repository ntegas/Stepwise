-- Stepwise: skills + skill_sources tables (ADR-029).
--
-- 0002_canonical_schema.sql deliberately left these out of DEV-007's scope, stated not silent:
-- "none of these have a canonical Kotlin shape yet". That shape now exists (core/model/Skill.kt)
-- and is implemented here, matching DATA_MODEL.md §105's own long-documented-but-never-built
-- sketch.
--
-- skill_sources.source_id is polymorphic (an Activity or a Goal id, discriminated by
-- source_kind) - the same shape goal_activity_links.source_id/reminders.owner_id already have,
-- so no direct foreign key is possible across a type union, same reasoning as those.
--
-- Deliberately NOT reusing resolve_executable_owner(kind, ref_id): that function only resolves
-- task/activity/habit (ExecutableKind, core/model/Enums.kt), never goal - a skill_sources row
-- can be GOAL-kind (ADR-029 decision 2), which that function has no case for at all. A dedicated
-- resolver for this table's own activity|goal pair, matching SkillSourceKind's own domain
-- meaning, rather than overloading a differently-scoped helper.

create type skill_source_kind as enum ('activity', 'goal');

create table skills (
  id uuid primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  title text not null,
  updated_at timestamptz not null default now(),
  version int not null default 1,
  deleted_at timestamptz
);

create index idx_skills_user_id on skills(user_id);

alter table skills enable row level security;

create policy "own rows" on skills for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Skills syncs via ARCHITECTURE.md §9's already-decided "low-risk scalar metadata" last-write-
-- wins tier (ADR-029 decision 4), the same server-enforced updated_at/version path every table
-- in 0003_sync_engine.sql's own trigger list already uses - attached directly here, the correct
-- precedent 0010_settings.sql already established for a table created after that migration ran
-- (0008_reminders.sql skipped this; not repeated here).
create trigger skills_enforce_sync_metadata
  before insert or update on skills
  for each row execute function enforce_sync_metadata();

create table skill_sources (
  id uuid primary key,
  skill_id uuid not null references skills(id) on delete cascade,
  source_kind skill_source_kind not null,
  source_id uuid not null,
  updated_at timestamptz not null default now(),
  version int not null default 1,
  deleted_at timestamptz
);

create index idx_skill_sources_skill_id on skill_sources(skill_id);

alter table skill_sources enable row level security;

create trigger skill_sources_enforce_sync_metadata
  before insert or update on skill_sources
  for each row execute function enforce_sync_metadata();

-- No direct user_id column on this table - ownership flows through skill_id, same shape
-- milestones/schedules already use for their own parent-scoped RLS.
create policy "own rows" on skill_sources for all using (
  auth.uid() = (select user_id from skills where id = skill_id)
) with check (
  auth.uid() = (select user_id from skills where id = skill_id)
);

create or replace function resolve_skill_source_owner(kind text, ref_id uuid)
returns uuid
language sql
stable
as $$
  select case kind
    when 'activity' then (select user_id from activities where id = ref_id)
    when 'goal' then (select user_id from goals where id = ref_id)
  end
$$;

-- Same "confirmed exploitable" shape DEV-007's adversarial review found for every other
-- polymorphic (kind, ref_id) column in this schema (goal_activity_links.source_id,
-- sessions.source_id, reminders.owner_id, 0009_reminders_owner_ownership.sql): RLS's
-- "own rows" policy above only checks that the caller owns the parent skill, never that
-- source_id actually belongs to that same user. Closed here from this table's first migration,
-- not retrofitted after the fact the way 0009 had to for reminders.
-- Adversarial review (FB-D08 bucket 4, MEDIUM): this function has no SECURITY DEFINER, so its
-- own `select ... from skills`/`resolve_skill_source_owner` lookups run under the CALLER's RLS,
-- same as every sibling ownership trigger in this schema. If the caller doesn't own `skill_id`,
-- the first lookup returns NULL under their RLS; if `source_id` also doesn't resolve under their
-- RLS, the second lookup is NULL too, and `NULL IS DISTINCT FROM NULL` is FALSE - a naive version
-- of this trigger would silently approve the row. Confirmed by direct exploit attempt that
-- `skill_sources`' own RLS `WITH CHECK` (the same `skill_id`-owner subquery) happens to reject
-- that exact case today - but that is a coincidence of the two checks sharing one subquery, not
-- a guarantee this trigger provides on its own. Fixed by rejecting outright when `v_skill_owner`
-- itself fails to resolve, so this function is correct independent of whatever RLS policy exists
-- on this table - the same latent gap exists in `check_goal_activity_link_ownership`/
-- `check_reminder_owner_ownership` (0002_canonical_schema.sql/0009_reminders_owner_ownership.sql)
-- and is tracked there as inherited debt, not fixed here (those migrations are already shipped
-- and reviewed; out of this bucket's scope to touch).
create or replace function check_skill_source_ownership()
returns trigger
language plpgsql
as $$
declare
  v_skill_owner uuid;
begin
  select user_id into v_skill_owner from skills where id = new.skill_id;
  if v_skill_owner is null then
    raise exception 'skill_sources: skill_id does not resolve to an owned skill';
  end if;
  if resolve_skill_source_owner(new.source_kind::text, new.source_id) is distinct from v_skill_owner then
    raise exception 'skill_sources: source_id does not belong to the same user as skill_id';
  end if;
  return new;
end;
$$;

create trigger skill_sources_check_ownership
  before insert or update of skill_id, source_kind, source_id on skill_sources
  for each row execute function check_skill_source_ownership();
