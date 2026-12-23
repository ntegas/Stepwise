# ADR-023 — Routine and programme composition

**Status** — Product rules accepted by the owner for FB-W03. Internal architecture review cleared additive W04 design. W04 implementation evidence is pending.

## Context

PRODUCT_CANON §§78–79 require independently scheduled children, stable history, shared Today/Plan/widget projections and one execution fact per action. DATA_MODEL's composition extensions require a durable historical association. Existing recurrence rules already own schedules for executable sources, and Sessions already own actuals and their contribution to goals. Today and Plan share occurrence resolution. CompleteOccurrenceUseCase currently persists a Session, its metrics and outbox work before it links the recurrence occurrence in a separate transaction. Repeating that command for each child cannot provide atomic bulk completion.

## Accepted product rules

1. A membership edit takes effect on the next local calendar day. The current and previous days keep their scheduled children and order, including days that have no Sessions. Resolve the effective date at the edit using the app's calendar-date policy and retain that date with the revision so a later device time-zone change cannot reinterpret the cutover.
2. Routine and programme Partial derives from eligible child outcomes. A parent has no independent execution outcome that could add actual time, metrics or progress. Unscheduled and unused on-demand actions do not count as missed. An empty scheduled day does not count as a miss. Completed or partially completed children keep their own actuals.
3. Bulk Done is locally atomic. Repeated taps retain one execution fact per child and preserve existing actuals. If a candidate that needs a write lacks a required actual value or otherwise fails validation, report the reason and commit none of the batch. Undo targets only facts created by that operation that have not changed since it committed. Any conflicting fact is preserved and identified in the result.

## Design and existing components

- Store ordered membership and its effective dates as canonical group data, with historical associations sufficient to reconstruct eligible children and their order even when no one completed them. Retain the schedule/placement revision or an equivalent replayable historical record. A mutable current RecurrenceRule cannot serve as the historical schedule. Keep the parent projection, adherence and aggregate metrics derived. Expansion is local UI state. Preserve existing source, occurrence and Session identities; a child occurrence shown through two groups still contributes only once.
- Keep independent scheduling in RecurrenceRule and ResolveOccurrencesUseCase. Reuse an existing rule/occurrence key where it represents a distinct placement correctly. A one-off Session key uses source and date, so two genuinely distinct placements of one reusable Activity on the same day must have distinct stable occurrence identities before those placements can ship. Preserve the original and display dates across moves. Reporting attribution and shift semantics remain FB-W08 decisions.
- Reuse canonical ownership checks, metric resolution, Session identity and the execution write logic. Introduce a domain-owned bulk transaction contract only where the current repository contracts cannot span the required writes. The data implementation encloses validation against current state, new Session/metric writes, occurrence association, the undo receipt and outbox effects in one Room transaction. Publish a refresh event after commit. Existing Done or actual-bearing facts are excluded from overwriting; show any remaining actions according to their real state.
- An undo receipt must identify the exact writes from the committed operation. A server-confirmed sync version alone cannot detect another local edit. Check the recorded local write identity in the transaction before tombstoning eligible facts through the canonical path. If the batch linked a newly created fact to a preexisting occurrence, undo must restore the prior association when that association is still the batch's write. Retry of completion or undo must converge without duplicate facts or progress. A separate local confirmation does not promise atomic visibility on another device through the current per-row outbox.
- The owner selected preservation of existing Partial and Missed records, including records without metrics. Bulk Done completes the remaining pending children and reports which existing records it preserved. Cancelled facts and ordinary tombstones are protected from bulk overwrite. A consumed Undo receipt permits completion again only while the same owner's reverted fact and occurrence have not changed. Moving or undoing an existing fact remains a separate action; W08 owns how rescheduled facts participate across revisions.

## Alternatives

Live membership links are simpler but change the apparent plan for old days. A snapshot only at completion loses the denominator for missed days. Embedding executable children in each group loses reusable source identity. Effective-dated associations preserve these requirements without adding a parallel execution model. An explicit parent-only Partial would introduce an outcome with no child fact to reconcile. Per-item bulk writes with reconciliation could preserve honest feedback, but the owner selected local atomicity and limited undo.

## Migration and verification

Use an additive Room migration from the current v8 database when W04 chooses the physical representation. Upgrade an existing database while preserving standalone task, activity, habit, recurrence and Session rows and their IDs. Existing rows get no inferred routine membership. Keep composition metadata canonical and local for the first beta. Scope groups, typed membership links, effective revisions, history and undo by owner, including filtering and export/deletion behavior. Any later synced representation needs compatible versions, outbox handling and a permissions review at its own gate. The existing Session outbox behavior remains the baseline for sync-enabled builds.

| Existing criterion | Verification |
|---|---|
| R-AC2, P1/P2 | RoutineRecurrenceTest and ProgrammeProjectionTest/FlexibleScheduleTest verify independent due dates and distinct placements. |
| R-AC3, P4 | RoutineStatusTest and ProgrammeOutcomeTest verify derived Partial, empty days and optional actions. |
| R-AC4 | RoutineBulkCompletionTest verifies repeat, existing actual preservation and undo conflict behavior. |
| R-AC5, P5 | RoutineAnalyticsRegressionTest and OnDemandAnalyticsTest verify one contribution per fact. |
| R-AC6, P6 | RoutineHistoryRecomputeTest and ProgrammeHistoryTest verify a change on day D leaves day D and prior zero-execution days intact, and takes effect on D+1. |
| R-AC7, P12 | RoutinePersistenceIntegrationTest and ProgrammeOfflineRegressionTest verify additive upgrade, restart and rollback of a late write failure. |
| R-AC8, P9 | RoutineCrossSurfaceTest and ProgrammeWidgetParityTest verify consistent Today/Plan/widget projections. |
| R-AC9 | RoutineExistingExecutionRegressionTest verifies standalone completion and timer identity. |
