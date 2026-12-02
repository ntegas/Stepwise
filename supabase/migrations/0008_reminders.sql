-- Stepwise: reminders table (DEV-027, ADR-019).
--
-- 0002_canonical_schema.sql already left `tasks.reminder_id` as a plain `uuid` with no foreign
-- key, with its own comment pointing here: "reminder_id has no FK yet — DEV-027 owns the
-- reminders table." This migration creates that table, backfills the missing FK on `tasks`, and
-- adds the matching `reminder_id` column to `habits` (which never had one at all — DEV-027's own
-- scoping pass found `/DATA_MODEL.md`'s `reminders.owner_type (task|habit)` sketch always implied
-- Habit should have had this since DEV-004, but no prior migration ever added it).
--
-- Relative-only (ADR-019): `minutes_before`, never a stored absolute `fires_at` — the concrete
-- fire instant is resolved fresh by the Android client from the owner's own current schedule,
-- the same "derived, not an independently-mutable value" principle 0007's `started_at`/
-- `paused_at` already applies to Timer elapsed time.

create type reminder_owner_kind as enum ('task', 'habit');

create table reminders (
  id uuid primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  owner_type reminder_owner_kind not null,
  owner_id uuid not null,
  minutes_before int not null check (minutes_before >= 0),
  updated_at timestamptz not null default now(),
  version int not null default 1,
  deleted_at timestamptz
);

create index idx_reminders_user_id on reminders(user_id);
create index idx_reminders_owner on reminders(owner_type, owner_id);

alter table reminders enable row level security;

create policy "own rows" on reminders for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Backfills the FK 0002_canonical_schema.sql deliberately left out. `on delete set null`, not
-- cascade: deleting a Reminder (Cancel) must never cascade into deleting the Task/Habit that
-- referenced it - the same direction every other optional-attachment FK in this schema already
-- takes (e.g. tasks.goal_id, tasks.project_id).
alter table tasks
  add constraint tasks_reminder_id_fkey foreign key (reminder_id) references reminders(id) on delete set null;

alter table habits
  add column reminder_id uuid references reminders(id) on delete set null;
