# ADR-031 — Routine dates, day moves, and archive

## Owner decisions

On 2026-12-18 the owner requested a move for one workout, replacing a workout on a selected day, removal from the schedule, and entry of the cycle dates. For replacement the owner chose to set the desired workout on the original day and separately pick a new date for the displaced workout. The existing weekday and interval patterns group different training days in a single routine.

## Schedule and execution

A routine uses the same composition and effective-dated placement revisions. The editor exposes start and end dates using the existing date picker. An ordinary edit takes effect the next local date. An unstarted routine imported with its first revision in the future can replace only that still-future revision when saving an earlier pending edit.

ADR-024 continues to govern shifting remaining dates from tomorrow. A separate command shifts the cycle including its unmarked current workout. It writes the existing forward shift and today's move together.

A date move snapshots the affected local activity placements. The departure suppresses those steps on the original date. The arrival presents the snapshot on the destination date alongside unrelated steps. Completion uses the existing source and destination date identity. A previously moved workout can be moved again from its current unmarked date, including back to its original date. Its original move record is updated atomically. Moving a marked workout, a date that combines an arrival with unrelated scheduled steps, or an occupied day of the same routine is rejected. In a replacement the same transaction can vacate an otherwise occupied day. Other routines scheduled on the destination day stay scheduled. Future dated moves guard against a conflicting whole-cycle shift.

Removing a routine from the schedule archives it immediately in Today and Plan. The original archive day and earlier history remain readable. Dates from the following day until restoration do not contribute missed training. Restoration is accessible in Settings → Archive.

## Data and verification

Room v15 adds archive state, dated archive intervals and scoped day moves. Version 14 data defaults to active with its original dates and marks. The owner-scoped export includes the new records. The projection feeds Today, Plan, routine history and routine completion through the existing Use Cases. The data suite covers replacement, shift including today and archival history. The app suite covers invalid cycle date bounds.
