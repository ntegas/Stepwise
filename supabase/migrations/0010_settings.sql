-- Stepwise: settings table (DEV-030, ADR-021).
--
-- PRODUCT_CANON.md §58 names ten Settings items; this table stores the eight that are
-- genuinely state (ADR-021 point 1) - "Account" is an action (sign-out/delete, handled
-- elsewhere), "Backup/Sync configuration" is a read-only display of the sync engine's own
-- existing state, neither is a column here.
--
-- Keyed directly by auth.users.id, not a separate client-generated id - a settings row is
-- always 1:1 with the account (ADR-021), so there is nothing a second id would disambiguate,
-- and this lets `on delete cascade` be the entire account-deletion story for this table.

create table settings (
  user_id uuid primary key references auth.users(id) on delete cascade,
  language text not null default 'en',
  units text not null default 'METRIC',
  currency text not null default 'USD',
  theme text not null default 'SYSTEM',
  notifications_enabled boolean not null default true,
  widget_detail_level text not null default 'FULL',
  updated_at timestamptz not null default now(),
  version int not null default 1,
  deleted_at timestamptz
);

alter table settings enable row level security;

create policy "own row" on settings for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Settings syncs via ARCHITECTURE.md §9's already-decided "low-risk scalar metadata"
-- last-write-wins tier, the same server-enforced updated_at/version path every table in
-- 0003_sync_engine.sql's own trigger list already uses - attached directly here rather than by
-- editing that migration's historical array.
create trigger settings_enforce_sync_metadata
  before insert or update on settings
  for each row execute function enforce_sync_metadata();
