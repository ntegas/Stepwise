# Stepwise — start here

Native Android app (Kotlin, Jetpack Compose). Everything a person does is one thing: a **deed** ("дело").
Read the file that fits the task before changing anything.

| File | What it decides |
| --- | --- |
| `ANTI_ERROR_STANDARD.md` | How work is checked. Read in full before any task. |
| `PRODUCT_CANON.md` | What the app does and does not do. |
| `docs/design/README.md` | Where the approved screens are and how to compare with them. |
| `ARCHITECTURE.md` | Modules, data flow, where a new piece of code belongs. |
| `DATA_MODEL.md` | Records, occurrence keys, what is stored and what is computed. |
| `DESIGN_SYSTEM.md` | Colors, type, sizes, shared components. |
| `DEVELOPMENT_PROTOCOL.md` | Rules for code structure. |
| `ROADMAP.md` | Order of work. `PROJECT_STATE.md`: what is done and checked. `DEVELOPMENT_LOG.md`: why. |
| `ADR/` | Decisions that are not reopened silently. |
| `docs/security/` | Security rules and the threat model. |

Rules that win over convenience:

1. The product and the design were agreed with the owner screen by screen. If code needs something different, show the
   conflict and wait for a decision; do not change it silently. Anything the owner did not ask for is proposed in words first.
2. No pop-up windows, one plain rule instead of an extra option, no guilt ("not done", lost streaks) in history.
3. The owner reads Russian. User texts exist in Russian and English resources, never in code.
4. The app from before 30 December 2026 (tasks, activities, habits, routines, programmes) is gone from this branch.
   Its code and documents are in git history up to commit `d53daa6`; they are not a source of requirements.

Build and check: `./gradlew build` (tests, ktlint, detekt). One module: `./gradlew :domain:test`.
