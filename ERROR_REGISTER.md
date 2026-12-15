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

## ERR-003 — "Different days for each step" detour discarded already-typed steps

- **Scenario**: on the blank Task/Action form, a user types one or more checklist step titles, then wants per-weekday-different-steps scheduling (owner's variant B).
- **Expected** (owner's 2026-12-15 protocol §4): the action upgrades in place; already-entered data is never discarded.
- **Actual**: `TaskWeekdaysPicker.canStartStepSchedule()` only offered the "Different days for each step" button while `steps.isEmpty()` — so a user who had already typed steps had to delete them first to even discover this path existed, and the navigation to Routine creation (`routineCreateRoute`) carried only the title, dropping any steps that were somehow still present.
- **Repro**: type ≥1 step on a blank Task form; the schedule-steps button never appears until all steps are removed.
- **Root cause**: the gate treated "has steps" as disqualifying rather than as something to carry over; `routineCreateRoute`/`RoutineEditorViewModel` had no parameter to receive carried-over step titles.
- **Affected levels**: Compose UI (gate condition), event handling (`onScheduleSteps` callback shape), navigation (route/args), ViewModel/state (`RoutineEditorViewModel.loadDraft`).
- **Files**: `TaskWeekdaysPicker.kt`, `TaskFormScreen.kt`, `TasksSearchNavGraph.kt`, `RoutineNavGraph.kt`, `RoutineEditorViewModel.kt`, `QuickAddType.kt` (KDoc).
- **Existing constraint**: this project's own review panel had already flagged the detour itself (not just the data-loss) as a discoverability regression awaiting an owner decision (`PROJECT_STATE.md`'s review entry) - not silently resolved here; the owner's already-given §4 rule is what resolves the data-loss half.
- **Fix**: gate now allows non-empty steps through (`steps.all { it.title.isNotBlank() }` instead of `steps.isEmpty()`); step titles are joined with a control-character separator (`ROUTINE_STEP_SEPARATOR`), passed as a second nav argument, and seeded into the Routine draft via the same `newSteps` draft-step mechanism `addDraftStep` already used - no new persistence path.
- **Risk to other features**: none identified — `RoutineEditorState.canSave`/`save()` paths are unchanged; only how the initial draft is seeded changed.
- **Regression test**: `RoutineEditorViewModelTest`'s "steps carried over from the Task form seed the draft without data loss" asserts carried-over steps appear in `ordered`/`newSteps` before save; a device check per `USER_SCENARIOS.md` SC-002/SC-003 is still needed (see `REGRESSION_MATRIX.md`'s FIX-01–02 row).
- **Verification result**: IMPLEMENTED, not yet LOCALLY VERIFIED/CI VERIFIED (see `PROJECT_STATE.md`'s FIX-01 status entry — verification is batched to the end of FIX-01–06 per the owner's 2026-12-15 instruction).
- **Evidence**: pending — will be added once the batch's local build/tests/CI run.
- **Remaining limitations**: the discoverability half (Routine creation is still a visually distinct screen, not an in-place expansion of the same Task form) is unresolved and tracked separately; date/time/goal/project/priority still block this path since Routine has no slot for any of them yet, so those remain the next real gap (see FIX-03/04 scheduling-sufficiency check in `ROADMAP.md`).

## ERR-004 — Today's Quick Done check circle permanently locked once an item was marked done

- **Scenario**: a user taps Today's check circle for a quick "Done" mark, then immediately realizes it was a mistake (wrong item, wrong day) and wants to undo it from the same row.
- **Expected** (owner's 2026-12-15 protocol §5/§6, three-state mark ○→🟢→🟠→○): a mark is always correctable, never permanently blocked, with no duplicate completion record created on re-completion.
- **Actual**: `TodayScreen.kt`'s `TodayCheck` passed `enabled = !item.isCompleted` to `StepwiseCheckCircle` — once `onQuickDone` succeeded, the circle disabled itself with no tap target at all; `TodayViewModel` exposed only `onQuickDone` (always `ExecutionStatus.DONE`) and reschedule, no undo. `TodayCheckState.kt`'s own comment ("A recorded result locks Quick Done even when the outcome wasn't Done") confirms this was a deliberate prior design choice, not an oversight — but one that directly contradicts the owner's rule.
- **Repro**: tap an undone Today item's check circle; it becomes permanently non-interactive.
- **Root cause**: no domain-layer "undo a quick completion" primitive was wired to Today at all; the UI's only lever was disabling the control once done.
- **Affected levels**: domain (new `UncompleteOccurrenceUseCase`; `CompleteOccurrenceUseCase.executeWithoutEvent`'s `restoreUndone` default), DI (`ActivityWriteUseCaseModule`), ViewModel (`TodayViewModel`), Compose UI (`TodayScreen.kt`'s `TodayCheck`/`TodayItemRow`/`AgendaActions`/`agendaItems`).
- **Files**: `UncompleteOccurrenceUseCase.kt` (new), `CompletionModels.kt`, `CompleteOccurrenceUseCase.kt`, `MarkRoutineChildUseCase.kt`, `MarkProgrammeChildUseCase.kt`, `ActivityWriteUseCaseModule.kt`, `TodayViewModel.kt`, `TodayScreen.kt`, `TodayViewModelTest.kt`.
- **Existing constraint**: `DeleteSessionUseCase` (tombstone-via-`sync.deletedAt`) was already the reviewed, reused primitive for "undo a completion" (`UndoCompositionCompletionUseCase`'s own path) — reused here rather than adding a new write path; `MarkRoutineChildUseCase`'s existing `quickStatuses`/`detailedExecution()`/`hasDetails` gate (refuse to blind-discard a session carrying notes/metric values; the caller should use the item's detail view instead) was generalized into shared `CompletionModels.kt` declarations (`QUICK_COMPLETION_STATUSES`, `requiresDetailView()`, `SessionRepository.hasRecordedDetails()`) rather than copied a third time.
- **Fix**: new `UncompleteOccurrenceUseCase.execute()` tombstones the Session via `DeleteSessionUseCase`, refusing (not silently discarding) when the session isn't a quick-set status or carries recorded detail. `CompleteOccurrenceUseCase.executeWithoutEvent`'s `restoreUndone` default changed `false`→`true` so the plain public `execute()` path (the only one `TodayViewModel` and every other non-Composition caller use) always clears a stale tombstone on a genuine new completion write, closing the "re-complete after uncomplete gets stuck" landmine this change would otherwise introduce — verified safe by reading all 6 existing `executeWithoutEvent` call sites (`MarkRoutineChildUseCase`, `MarkProgrammeChildUseCase`, `CompleteCompositionDayUseCase`, `SetTaskStepCheckedUseCase` ×2), each of which already computes and passes its own explicit `restoreUndone` argument and is therefore unaffected by the default change. `TodayCheck`'s circle is now always enabled, branching `onClick` between `onQuickDone`/`onUncomplete` on `item.isCompleted`.
- **Risk to other features**: none identified for Routine/Programme/Composition completion paths (all pass `restoreUndone` explicitly, confirmed by direct read); Activity/Habit detail screens and Plan/Lists surfaces were not touched by this fix and may still lack their own correction affordance — tracked as a follow-up, not silently assumed fixed.
- **Regression test**: `TodayViewModelTest`'s "uncomplete then quick-done again does not get stuck on a stale tombstone" covers the full round trip; a device check per `USER_SCENARIOS.md` is still needed.
- **Verification result**: IMPLEMENTED, not yet LOCALLY VERIFIED/CI VERIFIED (verification batched to the end of FIX-01–06 per the owner's 2026-12-15 instruction).
- **Evidence**: pending — will be added once the batch's local build/tests/CI run.
- **Remaining limitations**: Activity detail, Habit detail, Plan and Lists surfaces were not audited/fixed in this pass — only Today's row. A rich-result session (one with notes/metric values) still requires the item's detail/history view to correct, by design (not a gap).
