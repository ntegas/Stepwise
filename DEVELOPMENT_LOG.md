# Development log

Newest first. What was decided and checked, and why.

## 30 December 2026: the app is written again

- The owner defined the product anew, approved the design and said to write the code with an empty start: "Начинай, данные не
  нужны". They also asked to remove old things from the repository "которые только хуже делают".
- Removed on branch `claude/project-thread-ld6bpo`: the old Android modules, the parked web app (`apps/web`, `packages`), the
  Supabase schema that never had a live project, 31 old ADRs, old product, roadmap, state and design documents with mockups.
  All of it remains in git up to `d53daa6`.
- The history of the old log and its CI incidents is there too. Lessons that still matter are in `ANTI_ERROR_STANDARD.md`.
