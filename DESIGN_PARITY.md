# Design comparison on Android

The review covers 22 route mockups and the shared TabBar. The Main mockup is an analysis board. Its behavior and link map are covered through the routes it describes.

The visual baseline is the light-theme Android API 35 artifact `stepwise-android-screens` from [CI #508](https://github.com/ntegas/Stepwise/actions/runs/49685002562). Each row compares the named capture with the matching mockup under [docs/design/ui](docs/design/ui) and identifies the Compose implementation. The fixture contains different dates, names and measurements from the design. The phone-width Russian captures are used where available. Code reviewed after this capture includes the changes already published in `d9a5983` and the current batch where noted.

The capture column records what was reviewed. A capture from the baseline does not certify the revised APK. The old `Projects.png` is a My lists capture. The updated automation captures both actual destinations separately.

| Target | Android baseline | Code and comparison |
|---|---|---|
| Auth | `Auth.png` | `SignInScreen.kt` renders the Stepwise mark, large title, grouped email and password, and bottom action. The English fixture has a short one-line subtitle and does not show the longer Russian wrap. |
| Today | `Today-phone-ru.png` | `TodayScreen.kt` and `RoutineAgendaScreens.kt` show the progress header, focus card, inbox and weekly review controls, and overdue action pair. The capture shows collapsible routines in the agenda where the mockup shows standalone rows with a timer and overflow. |
| Timer | `Timer.png` | `TimerComponents.kt` renders the full-screen timer, activity title and three bottom controls. The captured paused timer uses an amber ring and play control, while the reference shows an active blue ring and pause control. The capture has no Health label or plan summary. |
| QuickAdd | `QuickAdd-phone.png` | `QuickAddSheet.kt` shows the text field above the Action and Goal tiles. The mockup's six tiles predate the unified action decision. Its parsed confirmation is absent in this image because it captures an unsubmitted draft. |
| Inbox | `Inbox.png` | `TaskInboxScreen.kt` has the large header, inline capture and Schedule control. The baseline shows two add buttons near the bottom. The local button was removed in `d9a5983`. Recheck the single global add action in a new capture. |
| Search | `Search.png` | `SearchScreen.kt` shows the query field, type filters and category badge. The Android fixture returns one result and the mockup shows several entity types and recent history. The narrow filter row scrolls horizontally. |
| Goals | `Goals-phone-ru.png` | `GoalsListScreen.kt` shows the two segments, library tiles and goal cards. The Android library includes Programmes and Inbox. The baseline's second add button beside search was removed in `d9a5983`, following the owner's simplified entry point. |
| GoalDetail | `GoalDetail.png` | `GoalDetailScreen.kt` shows goal progress, a pace/forecast section, weekly bars and linked actions before the pinned action. The fixture is a goal on its creation day, so the pace card shows an explanation and no forecast date. |
| GoalForm | `GoalForm.png` | `GoalFormScreen.kt` remains the separate form used by global Add / Goal. The screenshot includes the live tracking selector, date field and More Options, while the mockup shows the selected date as a compact chip. |
| LifePlan | `LifePlan.png` | `LifePlanOverviewScreen.kt` shows the vision card, area attention section, and area rows. The captured fixture has no saved vision or attention data, so it displays the add prompt and empty-state copy. |
| Vision | `Vision.png` | `VisionFormScreen.kt` shows the large free-text panel and links to individual area visions. The image contains one area and an empty whole-life vision. The mockup presents multiple areas with saved text. |
| Projects | Missing at this revision | `ProjectListScreen.kt` renders grouped project rows, linked-goal titles and completion progress. The current batch uses the reference's large title and subtitle and adds a screenshot reached through Goals / Projects. The script confirms the route using New project and the same Home repairs fixture. |
| Habits | `Habits.png` | `HabitsListScreen.kt` shows a habit row linked to its detail. The screenshot lacks the per-row completion control and seven-day dots shown by the mockup. |
| Activities | `Activities.png` | `ActivitiesListScreen.kt` shows the grouped library and coloured icons. The captured titles have no elapsed totals beneath them. The mockup shows duration or quantity per row and a separate archive link. The app archive is now reached through Settings. |
| Activity | `Activity.png` | `ActivityDetailScreen.kt` has timer and record controls, a period grid, linked goals and recent records. The fixture has no recorded sessions or linked goals at capture time, so that part of the design appears as empty-state copy. |
| Plan | `Plan-phone-ru.png`, `Plan-week-ru.png` | `PlanScreen.kt` shows the four-window selector, calendar strip or grid, agenda and reschedule action. The month capture defaults to the current month; the weekly capture is the comparable state for the reference's week strip. |
| Progress | `Progress-phone-ru.png` | `ProgressScreen.kt` shows a period selector, execution card, distribution bar and drill-down controls. The Android fixture opens the Goals segment. The mockup uses an area summary followed by the top activities, so that reading order differs. |
| LifeArea | `LifeArea.png` | `LifeAreaGoalsScreen.kt` displays four metric panels, a vision card, and linked goals and actions. The fixture has one active goal and no time or trend data, so several values are blank. |
| History | `History.png` | `HistoryScreen.kt` groups recorded sessions under date sections and offers Edit session. The fixture shows one session. Multiple months, pagination and the editor sheet are not visible in this image. |
| WeeklyReview | `WeeklyReview.png` | `WeeklyReviewScreen.kt` shows the blue execution return, distribution summary and next-week action. The sparse fixture omits the advice/evidence card populated in the reference. Capture a populated recommendation to compare its action row. |
| PersonalHistory | `PersonalHistory.png` | `PersonalHistoryScreen.kt` shows the year summary and skills in the fixture. The reference has a fuller lifetime card and a timeline under Skills. The timeline is absent from the capture. |
| Settings | `Settings.png` | `SettingsScreen.kt` shows the account card, My life list and preferences. Android exposes language, units, currency and theme with inline selectors. The mockup shows compact trailing values for several of those settings. |
| TabBar | `Today-phone-ru.png`, `Plan-phone-ru.png` | `FloatingTabBar.kt` shows the capsule, four destinations and separate add button. The baseline capsule sits closer to the edges than the mockup. The current batch applies the standard horizontal gutter and inter-control gap at regular width. The compact treatment remains in place. |

## Local Android spot check

The Android 35 closeout captured 21 of the 23 design targets, including the actual Projects route and the shared navigation. Sign-in requires the staging package and the populated History view in this comparison still uses the baseline capture. The updated routine screenshots cover weekday assignment, the same saved result in Today and Plan, and the next day after reopening. The screenshots are evidence for those states at the tested phone width.

## Verification still required on the updated APK

- Inspect the fresh CI artifacts for the authored revision and verify the remaining staging and populated-history states.
- The baseline compares the pictured state on each route. It does not cover every combination of theme, language, font scale, viewport, title length, keyboard, and empty or populated data.
- The light-theme reference does not define a final dark palette. Dark mode acceptance is contrast, legibility, control reachability and layout stability.
- Runtime behavior remains governed by the approved product decisions and the Android regression journey. Screenshot comparison covers visual structure.
