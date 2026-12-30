# Architecture

```
:domain   pure Kotlin   records, engines, backup format          no Android, no database
:data     Android       Room database behind one class, Store    knows :domain
:app      Android       screens, widget, notifications, alarms   knows :domain and :data
```

## How an action travels

1. A screen, the widget or a notification calls one method of `Actions` in `:app`.
2. `Actions` passes the current `Data` to an engine in `:domain`. The engine returns a list of `Change`s and touches nothing.
3. `Store.update` writes the changes in one database transaction, then publishes the new `Data`.
4. Everything on screen, the widget and the alarms are recomputed from `Data`. Undo is `Data.undoOf(changes)`.

Every surface uses the same path, so a deed marked in the widget and in the app gives the same result.

## Engines

| Engine | Answers |
| --- | --- |
| `Recurrence`, `Circle` | On which days a deed comes |
| `Planner` | What a day looks like: rows, steps, order, overdue, soon |
| `Marking` | What a tap changes: marks, goal gain, slot time |
| `Timers`, `Tick` | Running timers; what time does by itself |
| `TimeSpent` | How long something took, each minute once |
| `Progress` | Every number about a goal, milestones |
| `Past`, `Way` | The history of a deed or a list; growth, comparison and records of any row of gains |
| `Stats` | "Статистика": deeds, spheres, time, what to be proud of |
| `Editing` | Adding, moving, copying, deleting, ordering |
| `Backup` | The saved copy |

Engines get the date, the time zone and new ids from outside and never read a clock themselves.

## Why memory holds everything

One person's records are thousands, not millions: loading takes a fraction of a second and any question is a plain function
over `Data`. See `ADR/ADR-001-one-deed-one-store.md` for the limits of this choice.

## Flavors

`dev` (`com.stepwise.app.next`) has no internet permission at all. `staging` and `prod` get it only with the account stage.
