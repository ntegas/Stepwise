-- Stepwise: ownership-consistency trigger for reminders.owner_id (DEV-027 review panel, HIGH -
-- security + adversarial reviewers both independently found this).
--
-- `reminders` has the same polymorphic (owner_type, owner_id) shape as `schedules`/
-- `goal_activity_links`/`sessions.source_id` - no FK is possible across a type union, and RLS's
-- `auth.uid() = user_id` policy only checks the row's own user_id, never that owner_id actually
-- belongs to that same user. 0002_canonical_schema.sql already closed this exact gap for those
-- three columns (DEV-007 adversarial review, "confirmed exploitable") via
-- resolve_executable_owner(kind, ref_id) + a BEFORE INSERT OR UPDATE trigger per column.
-- 0008_reminders.sql shipped a fourth instance of the same shape without the matching fix -
-- this migration closes it the same way, reusing the existing helper function unchanged.

create or replace function check_reminder_owner_ownership()
returns trigger
language plpgsql
as $$
begin
  if resolve_executable_owner(new.owner_type::text, new.owner_id) is distinct from new.user_id then
    raise exception 'reminders: owner_id does not belong to the same user as this reminder';
  end if;
  return new;
end;
$$;

create trigger reminders_check_owner_ownership
  before insert or update of owner_type, owner_id, user_id on reminders
  for each row execute function check_reminder_owner_ownership();
