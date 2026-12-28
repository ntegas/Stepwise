# ADR-027 — Weekly Android actions

Android actions without checklist steps can choose weekdays in the existing action form. An initial schedule starts on the selected date, or on the current local day when the date is blank. It does not generate past occurrences. Adding a repeat to an existing action or editing its active weekdays or time takes effect from the next local day. A scheduled revision that has not started and has no materialized occurrences can still be edited in place.

The app uses the existing Task and weekly RecurrenceRule models, with no Room schema change. Saving the Task and schedule uses the shared Room transaction. A replacement keeps the old rule and its ID, bounds its virtual dates, and gives future occurrences a new rule ID. This preserves old Sessions, marks, and originally planned past dates. A move recorded under the old schedule still appears on its display date. Materialized rows take precedence over a purely virtual duplicate for the same action and day.

The schedule can be edited in the action form. Stopping repeats, checklist steps per occurrence, and shifting an ordered programme are outside this action-form slice. Reminders use the earliest future timed occurrence across the retained rules.

Verification covers creating Monday and Wednesday, editing Wednesday to Thursday, preserving an actual Monday completion and its Session identity, and reopening the schedule in the Android offline scenario.
