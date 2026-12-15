# ERROR_REGISTER.md — Stepwise Bug/Incident Register

Append-only register of concrete bugs found during FIX-00–15 and beyond, in the owner's mandatory per-bug format. This is a register of *specific, reproduced defects* — not a restatement of `ANTI_ERROR_STANDARD.md` (the general process), `REGRESSION_MATRIX.md` (what to re-check after a change), or `DEVELOPMENT_LOG.md` (the narrative journal). A CI incident that is purely infrastructure/test-script, not a product defect, belongs in `DEVELOPMENT_LOG.md`'s per-§17 diagnosis entries, not here, unless it also reveals a real product bug.

## Record format

Each entry: ID (`ERR-NNN`), scenario, expected, actual, repro steps, root cause, affected verification levels (per the 12-level chain), files touched, existing constraints that applied, proposed/applied fix, risk to other features, regression test added, verification result, evidence (device/build/date), remaining limitations.

## ERR-001 — Routine with a due step anchored to tomorrow instead of today

- **Scenario**: owner creates a new local routine with a due step and expects it to appear starting today.
- **Expected**: the step appears on today's agenda when today is in the routine's schedule.
- **Actual** (found during the 2026-12-14 on-device audit): the first revision of a new routine was forced to tomorrow regardless of schedule.
- **Repro**: create a routine with a due step on the owner's own device; observe it missing from Today.
- **Root cause**: Room forced every first revision through the same date-shift path used for *edits* to an existing routine, which intentionally defers to tomorrow; creation has no such reason to defer.
- **Affected levels**: UseCase (creation path), business rules (anchor-date selection), database (insert transaction).
- **Files**: see `DEVELOPMENT_LOG.md` 2026-12-14 entry for the exact creation/editor files touched.
- **Existing constraint**: edits to an *existing* routine's composition still take effect tomorrow, per the ADR-023/024/025 reschedule decisions — this fix must not change that.
- **Fix**: first revision uses insert-only keys in the creation transaction so it anchors today; edits still anchor tomorrow.
- **Risk to other features**: none identified — edit path untouched.
- **Regression test**: real database checks for creation, editing and weekday exclusion; Android assertions on creation, the gap, and the next occurrence before the shift.
- **Verification result**: fixed, locally and CI verified per the 2026-12-14 log entry; combined static checks passed.
- **Evidence**: `DEVELOPMENT_LOG.md`, "2026-12-14 — Phone audit and first scheduled day."
- **Remaining limitations**: none disclosed beyond what that log entry states.

## ERR-002 — Offline-journey CI test's "choice" tap landed on the wrong screen

- **Scenario**: CI's offline smoke test taps a routine's "Done" status chip to collapse a group.
- **Expected**: the tap lands on the intended `FilterChip` and collapses the routine group.
- **Actual**: the tap landed on an unrelated "Edit action" screen for a different, earlier-created action.
- **Repro**: reproduced identically across two independent CI runs (`152408777101` on `f7d616a`, `152438191479` on `cd34e43`).
- **Root cause**: the test script's own `label_point "choice"` lookup picked the first document-order match whose descendant text was exactly "Done," with no size/role disambiguation — not an app bug.
- **Affected levels**: test-script only (no app levels affected).
- **Files**: `.github/scripts/check-offline-launch.sh`.
- **Existing constraint**: none specific; this is a test-infrastructure defect, not a canon conflict.
- **Fix**: select the smallest-bounding-box candidate among all structurally-matching, package-scoped controls, instead of the first in document order.
- **Risk to other features**: none — test-script-only change.
- **Regression test**: two Python fixtures (benign + adversarial) confirming correct/smallest selection; the script's own pre-existing `check_agenda_lookup` self-test re-run and passing.
- **Verification result**: fixed; confirmed by CI run on `c7fefdc` going fully green.
- **Evidence**: `DEVELOPMENT_LOG.md`, 2026-12-15 CI-diagnosis entries.
- **Remaining limitations**: none disclosed.
