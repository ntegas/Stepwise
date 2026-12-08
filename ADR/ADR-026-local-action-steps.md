# ADR-026 — Steps on a one-off Android action

The owner selected an action with ordered steps and automatic completion when the last step is checked. The action stays on the existing Task route and retains its own date or Inbox placement.

- A step has a stable local ID, title and check. Task owns this data and exports it with the task. Room 11→12 adds nullable step storage, and old tasks start with an empty list. Existing routine and programme membership, recurrence and Session IDs stay intact.
- Partial progress comes from the check marks without creating a Session. The final check writes the marks and the canonical Done Session with its normal metric and outbox work in the existing Room transaction. The completion date identifies that Session even if the task date changes afterward. An undated action uses the local date of the final check. Existing execution records take precedence over a new checklist completion.
- Android opens tasks from Today, Plan, Inbox and Search. Today and the Widget expose task steps through the app for actions with a checklist. Step checking is limited to one-off tasks. The checklist has a single local history for this first package.
- The completed checklist is read-only. Reopening its checks after deleting its Session and per-occurrence checks for repeating tasks require separate behavior decisions. Checklist data is currently local; this package does not define a cloud sync format.

Verification covers old database migration, step order and identity after reopening, preservation of an existing execution, rollback of the final check on outbox failure, a single Done Session, and the offline Android interaction.
