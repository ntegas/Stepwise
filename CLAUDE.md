# Stepwise — Session Entry Point

This file is auto-loaded at the start of every Claude Code session opened against this repository. It is intentionally short — it exists to point at the canonical documents below, not to duplicate them. Read the ones relevant to the task before acting; do not re-derive a decision that already lives in one of them.

## Read this first, every session, before starting any task

**`/ANTI_ERROR_STANDARD.md`** — read in full before starting any task in this repository (analysis, documentation, or code), no exceptions for tasks that look small or routine. It is the audit/change-management process binding on all work here: anti-duplication search, consistency audit, affected-consumer inventory, how to surface a conflict instead of silently resolving it, and the periodic-retrospective mechanism. This is not optional context — it is the first read of every session.

## Read before acting

- **`/PRODUCT_CANON.md`** — the product: the Master Product Concept, the non-negotiable UX principle, the concept-change process. Start here for "what is Stepwise and why."
- **`/ARCHITECTURE.md`** — the canonical, detailed technical architecture: stack, layers, modules, offline-first/sync, backend, the Home Screen Widget, testing, the Architecture Decision Record, open questions.
- **`/DATA_MODEL.md`** — entities, fields, relationships, the automatic-cascade/source-of-truth rule, sync metadata columns.
- **`/DEVELOPMENT_PROTOCOL.md`** — binding rules for how code in this repo must be structured (centralization, no duplicated logic, module boundaries, etc.).
- **`/ROADMAP.md`** — the single authoritative implementation sequence (DEV-000...DEV-037), operating mode, checkpoints, commit discipline, branch safety, multi-agent coordination, product-owner interaction, and the environment/verification-debt framework. Check this before assuming what comes next.
- **`/PROJECT_STATE.md`** — current phase, what's done, what's next, verification debt. Check this before assuming where the project is.
- **`/DEVELOPMENT_LOG.md`** — append-only historical journal: completed stages, significant decisions, verifications performed, retrospective findings. Not a git-history mirror — read it for the "why" behind past decisions.
- **`/CALCULATION_ENGINE.md`, `/DESIGN_SYSTEM.md`** — scaffolded; real content (formulas, tokens) arrives in their own phase per `/PROJECT_STATE.md`. Do not invent content into these ahead of that phase.
- **`/ADR/`** — one file per significant architecture decision. Check here before revisiting something that looks already-decided.
- **`/docs/security/`** — `SECURITY_ARCHITECTURE.md` (includes the S0-S3 Security Review Levels), `THREAT_MODEL.md`, `SECURITY_TEST_MATRIX.md`, `DEPENDENCY_POLICY.md`, `INCIDENT_RESPONSE.md`, `AI_CODE_SECURITY.md`. Security is cross-cutting, not a post-development pass — read the relevant file for whatever layer you're touching (domain, sync, backend, auth, widget, notifications, billing, CI/dependencies).
- `/docs/functional-analysis.md`, `/docs/scope-of-work.md`, `/docs/play-store-checklist.md` — supporting breakdowns, referenced from the canonical docs above.
- `/docs/dev-plan-detailed.md` — per-DEV-task prompt/expected-result/verification-checklist detail for the same DEV-000...DEV-037 sequence `/ROADMAP.md` governs; `/ROADMAP.md` and the repository stay authoritative where the two disagree.
- `.claude/agents/stepwise-*.md` — the internal review panel (architecture/design/logic/security/adversarial/user-flow reviewers + an administrator) invoked per DEV task before commit; see `/ROADMAP.md`'s "Internal Review Panel" section for when each runs and what it does and doesn't substitute for.
- `/docs/design/DESIGN_HANDOFF.md` + `/docs/design/ui/` — proposed Apple-HIG-style UI redesign (23 mockup screens, tokens, nav map, code mapping). A proposal, not canon: its §7 lists conflicts that need an owner decision before implementation.
- `/docs/android-stack.md`, `/docs/android-architecture.md` — superseded (React Native/Expo era). Historical only; never build against them.

## The one rule that overrides convenience

Per `/ANTI_ERROR_STANDARD.md` and `/PRODUCT_CANON.md`'s concept-change process: if implementing something requires changing an already-decided piece of product concept or architecture, **do not change it silently**. Show the conflict, the affected consumers, the options, and wait for a decision.


## Functional Beta owner handoff
Read PRODUCT_CANON.md §§78–79, ARCHITECTURE.md Routine/Programme extensions, ROADMAP.md FB-R01 and FB-P01–FB-P04 and PROJECT_STATE.md before related work. Plan once, follow daily. No mandatory detailed daily logging. Reuse execution, timer, recurrence and widget; separate adherence, effort and goal progress. No deferred gamification. Resolve design gates per ANTI_ERROR_STANDARD.md; integrate reviewed PR #3 before overlapping implementation.


## Coding sequence

For the approved action lists work, read [Lists and daily planning](ROADMAP.md#lists-and-daily-planning--continuation-after-fb-w14) and the Action lists entry in [PROJECT_STATE](PROJECT_STATE.md). Continue from the actual PR #3 head and its latest CI result. The existing Project relation backs named lists. Task dates and Session status stay on the original action.
Use ROADMAP.md FB-W00–14 as the current implementation order, with its per-package engineering contract and existing anti-error/review rules. Record evidence in PROJECT_STATE.md. Do not mark a package complete on documentation or CI alone; distinguish device verification debt. Continue independent packages when a semantic gate blocks one. Coordinate one implementation owner per package.

Use the owner-approved accelerated design workflow in ANTI_ERROR_STANDARD.md §18. Coordinate parallel scopes, integrate related screens and verify the combined PR head on Android before closeout.
