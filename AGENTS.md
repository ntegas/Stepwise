# AGENTS.md — instructions for Codex and other coding agents

This repo's full agent entry point is `/CLAUDE.md`; read it and follow the same rules (they apply to every agent, not only Claude).

Mandatory, in order:
1. Read `/ANTI_ERROR_STANDARD.md` in full before any task.
2. Read `/PRODUCT_CANON.md`, `/ARCHITECTURE.md`, `/DEVELOPMENT_PROTOCOL.md`, `/ROADMAP.md`, `/PROJECT_STATE.md` as relevant.
3. Never change decided product concept or architecture silently — show the conflict, affected consumers, options, and wait for the owner.

UI work: follow `/docs/design/DESIGN_HANDOFF.md` and the mockups in `/docs/design/ui/`. They are a proposal; anything listed in its §7 needs owner approval first. Use tokens/components from `:core:designsystem`; no hardcoded strings (ru + en resources) and no raw color/dp literals in feature modules.

Build/CI facts: Android SDK is not available in the cloud sandbox; CI (GitHub Actions) is the source of truth. Run ktlint/detekt-style sweeps from `/ANTI_ERROR_STANDARD.md` §15 before pushing.

Use the owner-approved accelerated design workflow in ANTI_ERROR_STANDARD.md §18. Coordinate parallel scopes, integrate related screens and verify the combined PR head on Android before closeout.
