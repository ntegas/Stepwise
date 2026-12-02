-- Stepwise Phase 2 schema, continued (DEV-026, /ROADMAP.md — Timer Engine).
--
-- Closes a gap found while scoping DEV-026: ADR-012/ARCHITECTURE.md §19.8 already assumed a
-- Timer's `started_at` field existed on `sessions`, but no migration had ever added it (Timer
-- was accepted at the concept/status level - ExecutionStatus.IN_PROGRESS, concept §25 - well
-- before any task actually built it). `paused_at` is new with this same task, per ADR-018's
-- Pause/Resume mechanism (elapsed frozen at `paused_at - started_at`; Resume shifts
-- `started_at` forward rather than persisting a running-total counter, forbidden by
-- /DATA_MODEL.md §62/ADR-004).
--
-- Additive-only (two nullable columns, no default, no backfill needed - every existing row has
-- no Timer history and correctly reads back NULL for both) - no data-loss risk, matching every
-- other migration in this file. `enforce_sync_metadata()` (0003_sync_engine.sql) only touches
-- `updated_at`/`version` generically, so it needs no change for these new columns.

alter table sessions add column started_at timestamptz;
alter table sessions add column paused_at timestamptz;
