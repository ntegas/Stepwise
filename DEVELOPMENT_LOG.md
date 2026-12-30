# Development log

Newest first. What was decided and checked, and why.

## 30 December 2026: the app is written again

- The owner defined the product anew, approved the design and said to write the code with an empty start: "Начинай, данные не
  нужны". They also asked to remove old things from the repository "которые только хуже делают".
- Removed on branch `claude/project-thread-ld6bpo`: the old Android modules, the parked web app (`apps/web`, `packages`), the
  Supabase schema that never had a live project, 31 old ADRs, old product, roadmap, state and design documents with mockups.
  All of it remains in git up to `d53daa6`.
- The test build is `com.stepwise.app.next`, so it stands on the phone next to the old test app and does not replace it.
- All records are held in memory as one immutable `Data`; engines return lists of changes, so every action has an exact undo.
- Calendar: a past day shows what was done and one-off deeds that still wait since that day. Undone repeating deeds leave no
  trace. A list shown in parts is one row, not a hundred words. "All deeds" leaves the lines of such lists on their own page.
- Three reviewers (logic, a person's way through the app, structure) found about 35 mistakes before the first file. They are
  fixed; those of the engines are kept as tests in `ReviewTest`, those of the pages in `FlowsTest`. Rules that came of it: a
  new date wins over an earlier move; a deed without a day shows in Today on the day it is marked; correcting a past day offers
  "Вернуть"; actions are saved one after another; what was reached for a goal stays when its deed is deleted.
- Open question to the owner: leaving "Изменить" without "Сохранить" loses the changes, as drawn.
- The history of the old log and its CI incidents is there too. Lessons that still matter are in `ANTI_ERROR_STANDARD.md`.
