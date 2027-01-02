# Data model

Source of truth: `domain/src/main/kotlin/com/stepwise/domain/model`. Each record is one row (`type`, `id`, JSON).

| Record | Meaning |
| --- | --- |
| `Item` | A deed, step, line or list. `parentId` is what holds it; `schedule` is day, deadline, time, repeat, reminder. |
| `Mark` | The answer for one occurrence. No mark means not done. `byTimer`: a timer, not the person, made it partly done. Keeps the goal and the amount it gave at that moment. |
| `TimeEntry` | Time spent: from a timer, a slot, or typed. |
| `TimerRun` | A started timer. |
| `Move` | One occurrence changed this once: moved to another day (`toDay`), or its time made longer (`end`). |
| `DayOrder` | The person's order of one day. |
| `Session` | One start of a list "whenever I want". `isLeft`: taken out of Today, kept for the history. |
| `Goal`, `GoalEntry` | A goal; a number typed straight into it. |
| `Settings`, `Pulse` | Settings; when the app last marked deeds by itself. |

## Occurrence key

`itemId + key` names one occurrence: `once` for a deed that comes once, the planned date for a repeating one (it stays the same
after a move), `s:<session>` for a session. A step without its own repeat has the key of the deed that holds it.

## Stored and computed

Stored: only what the person said or what a clock measured. Computed every time, never stored: goal progress, milestones,
statistics, what is due, overdue, the position of a circle. One exception: the mark of a deed with steps is written together
with the marks of its steps, so that history does not change when steps are edited later.

`Item.earlier` keeps the repeats an item had before and the time it was put away, so a past day is shown by the plan of that day.

## Changing the model

- A new field needs a default value; old rows are read with it.
- Never rename a `@SerialName` or a type name in `Store`; they are in people's databases and saved files.
- Removing or changing the meaning of a field needs a migration that is tested on a file from the previous version.
