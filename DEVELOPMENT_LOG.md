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
- Goals and statistics. A goal is reached when the person says so or on the day its target is met; taking the last bit back
  opens it again. Milestones of a count are whole. Then-and-now and records appear only after a month, and only growth is
  shown. The year is the last 12 months. A deed is told in hours when at least half of its marks have time.
- Our default, told to the owner: what a goal counts can be changed until it has entries (kilometres can't become euros). A
  goal without a count may start counting at any time and takes its earlier hours and marks with it.
- A unit of up to three letters stands by the number ("120 км"); a longer word is written only with the target, as the person
  typed it ("33 из 100 слов"), because it would be wrong after other numbers.
- Open question to the owner: leaving "Изменить" without "Сохранить" loses the changes, as drawn.
- Settings, search, archive, first start, copy, notifications, widget. Three reviewers (security, misuse, a person's way) found
  about 25 mistakes; they are fixed and the worst are kept as tests (`BackupTest`, `SignalsTest`, `PhoneTest`). Rules that came
  of it: a file is checked record by record and strange ones are left out, because one bad date saved to the database would stop
  the app at every start; what was deleted on the phone comes back from a copy; settings of a copy are taken only while the own
  ones are untouched; a tap in the widget gives exactly what a tap in the app gives.
- `USE_EXACT_ALARM` is there because a countdown of 40 seconds must end on time while the app is closed. Google Play allows it
  for apps with timers and calendars and asks to explain it at publishing; without it alarms may come minutes later.
- The widget also shows "Скоро срок" at the bottom, as Today does: otherwise it would say "На сегодня дел нет" next to a deadline.
  It uses the font of the phone, because a widget cannot bring its own.
- The last look through the drawn screens (`RareScreensTest`) found three differences: no search on the calendar, the deeds of a
  goal without a count were folded away in its history, and a deed that marked itself showed its minutes twice. All are fixed.
  A timed deed with steps has no mark buttons after the timer is stopped, unlike the drawing: its steps decide.
- The phone asks for the permission to notify once, when there is something to tell for the first time.
- 2026-12-31, first run on the owner's phone (its language is Greek). Texts and dates come in one language now: the first language
  of the phone the app knows, or English. The form of a deed keeps its place after a step is added.
- The owner agreed: what was begun in "Создать" and left is kept and continued at the next ＋ (`Unfinished`). It is not a record,
  so it is neither counted nor copied to a file. "Начать заново" was added, because otherwise it could only be erased by hand.
- The owner found it unpleasant that a tap beside the circle leads to another page, and chose from three ways: the whole row marks,
  as the circle does. So every row, a step too, has "⋮" with "Подробнее", "Перенести", "Изменить", "Удалить". A timer button goes
  under the name where the row has other buttons. It differs from the drawn screens, which are older.
- The owner found the rows untidy: "⋮" at different places or missing, and a sheet icon nobody explained. One rule for every row
  now: on the right only the number or the timer and "⋮", always the last; steps, "Заметка" and "Перенести" (of a late deed) are
  written in words under the name and unfold there. The sheet icon is gone from the rows and the widget.
- More from the phone: the strip of an ended timer goes away by itself; marking a deed done ends its timer, a paused one too, and
  keeps the time it counted; statistics tell seconds while there is less than a minute; the end of a timer vibrates (a new
  channel `end2`, because a channel cannot be changed); what unfolds at the edge of the screen comes into view.
- `TrainingTest` lives six weeks of a training plan day by day, because the owner asked to use their plan as a test of the logic.
- A timer that does not mark leaves its deed partly done; one tap after it means "done" (`Mark.byTimer`), later taps go round as
  agreed. This was chosen by Claude, not by the owner, and can be changed.
- The training plan on the phone showed that one tap on a deed replaces the marks of all its steps with no way back. "Вернуть" is
  shown there now, as for a deleted deed; the owner agreed on 2026-12-31.
- The owner did not find where to write a note for a step, not even in its form. Proposed on 2026-12-31: "Заметка" is always on
  the page of a deed, stands first in the form of a step, and a short first line ("3×10") stays under the name while the rest
  unfolds.
- From the phone on 2.2.7: the end of a timer vibrates with the app open too; the calendar of "Перенести" opens at the month of the
  deed; steps opened or closed by hand stay so when a mark changes.
- "Убрать" of a started list "Когда захочу" erased its marks. Now what was done stays in the history and only an untouched start is
  forgotten. Chosen by Claude on 2026-12-31, not by the owner; it can be changed.
- The owner's four trainings had been put in as four deeds on weekdays; they need a circle, where moving one moves all that follow.
  The owner chose four in a row and then two days of rest, which the circle already does. A new start date or repeat forgets the days moved before and not marked yet; otherwise a moved day stayed at its old date.
  The start date stands on the page of the circle too.
- "Ближайшие" of a circle fell apart with long names of days: the date and the name shared one line. The date stands above the name
  now. `RoutineTest` makes a circle by hand, as a person does, on a narrow phone and with long names.
- The widget looked like notes to the owner. After four rounds of drawings they chose the simplest: "Сегодня" and the next days, a bar,
  the deeds on one line (source `widget-simple.html`, kept with the project files). They refused a ring, tiles, scenery, goals and
  "На завтра" in the widget: only what the app does already. They asked for three heights and for turning the days in the widget and on
  the main page. Chosen by Claude: the first deed with something left inside stands open; in the lowest widget what is not done stands
  first; a turned widget shows today again on the next day; coming days cannot be marked in the widget; past days stay in the calendar.
- Each row of the widget is drawn alone in `WidgetTest`, measured as a list of the home screen measures it.
- 2027-01-02: the owner wants past days on the main page, what was not done in the history, statistics that say what a deed belongs to
  and what happened on each day (source `past-days.html`, kept with the project files). The rule "history never shows what was missed" is
  gone. They decide themselves whether a missed training moves: the circle goes by dates now and no longer waits for the undone one. A
  training done on another day than planned still sets the circle going from there. Chosen by Claude: what was not done before a deed was
  written down, while it was paused or in the archive does not count as missed; what is left today counts only tomorrow; lists shown in
  parts keep no record of lines not done. Statistics count the rows of a day, so a list shown whole is one deed.
- The history of the old log and its CI incidents is there too. Lessons that still matter are in `ANTI_ERROR_STANDARD.md`.
