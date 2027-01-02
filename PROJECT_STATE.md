# State

Updated with every stage. "Checked" says how.

| Stage | State |
| --- | --- |
| 1. New rules, cleanup | Done on the branch |
| 2. Base | Engines and storage written; checked by unit tests |
| 3. Today, creating a deed, timers | Written; 17 screens compared by eye with the mockups; unit and screen tests pass |
| 4. Lists, circle, "whenever I want", calendar | Written; 17 screens compared the same way; tests pass |
| 5. Goals, history, statistics, balance | Written; 27 screens compared the same way; tests pass; engines reviewed |
| 6. Settings, archive, search, first start, data copy, dark theme, notifications, widget | Written; screens and the widget compared the same way; tests pass; reviewed for security, misuse and a person's way |
| 7. Account | Put off by the owner on 2026-12-31 until the app is tried on a phone; needs a server and an independent security review |

Checked on the owner's phone (up to 2.2.9, 2026-12-31): deeds, steps, lists, goals, search, calendar, timers, reminders,
notification buttons, saving a copy. 2.2.13 (past days, the circle by dates, new statistics) was not looked at on the phone yet. 2.2.12: turning the days, "Ближайшие", the widget at one height. Not checked there: other heights of the widget and rotation. Pictures for the comparison come from `ScreensTest`,
`ListScreensTest`, `GoalScreensTest`, `GoalFormTest`, `HistoryScreensTest`,
`SettingsScreensTest`, `RareScreensTest` and `WidgetTest` (`app/build/screens`).
