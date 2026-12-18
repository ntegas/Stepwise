# REGRESSION_MATRIX.md — What to re-check after a change (FIX-00)

General cross-cutting regression matrix. `/docs/security/SECURITY_TEST_MATRIX.md` stays the security-only matrix (S0–S3 levels) and is not duplicated here; this file is everything else — correctness/consistency regressions a change can silently cause elsewhere. Scenarios referenced below are defined in full in `USER_SCENARIOS.md`; this file only maps change areas to which scenarios/checks they put at risk.

| If a change touches… | Re-check |
|---|---|
| Action/Task/Habit/Activity/Project creation or the Unified Action Editor (FIX-01–02) | SC-001, SC-002; confirm the in-place upgrade rule still holds (no new object created when adding steps/repeat to an existing simple action) |
| Scheduling / recurrence / `schedules` table (FIX-03–04) | SC-002, SC-003, SC-010; confirm all three scheduling variants (daily/per-weekday/day-sequence) still produce the correct occurrence set, and that a composition edit still takes effect tomorrow while creation anchors today (`ERROR_REGISTER.md` ERR-001) |
| The three-state mark / completion system (FIX-05–06) | SC-004; confirm no duplicate completion records are created and the mark stays correctable (never locked) across Today/Plan/Lists/Progress |
| Life Area / Goal / progress calculation | SC-005, SC-007; confirm a Goal with no Life Area and an Action with no Goal both still work, and each `GoalProgressMode` renders correctly including MANUAL (fact-only) |
| Lists feature | SC-006; confirm list semantics stay distinct from a stepped action's semantics |
| Room schema, migrations, or the local-defaults seeder | SC-008; confirm no data loss/duplication across a force-stop/relaunch and a simulated in-place update; re-run the offline-launch CI script end to end, not just the step touched |
| Any settings toggle | SC-009; confirm the toggle changes observable behavior, not just a stored value |
| Date/time/recurrence boundary logic, timezone or locale handling | SC-010; confirm today/tomorrow, week/month/year-end, DST and timezone-change cases |
| `.github/scripts/check-offline-launch.sh` or any CI UI-automation selector | Re-run the script's own self-tests (e.g. `check_agenda_lookup`) and confirm selectors remain disambiguated by scope/size, not document order (`ERROR_REGISTER.md` ERR-002) |
| A screen covered in `docs/design/DESIGN_HANDOFF.md` §4 | Update `DESIGN_PARITY.md`'s status for that screen; compare against its mockup per `DESIGN_HANDOFF.md` §5/§8 before calling the screen done |

Per `ANTI_ERROR_STANDARD.md`: a change is not done on CI green alone. Record which of the rows above were actually re-verified, and on what device/build, in `PROJECT_STATE.md` against the owning task — not in this file, which stays a lookup table, not a log.
