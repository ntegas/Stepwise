# Android visual review · 14 December 2026

Scope covers the 23 handoff entries and shared TabBar. Main is the navigation analysis board. The local APK exposes 21 of the 22 app screens. Auth is exclusive to the connected build. Compare the synthetic API 35 captures in the stepwise-android-screens artifact with the corresponding ui/*.dc.html files. Screenshots are evidence for the captured state only. Navigation assertions remain separate from visual review.

| Reference | Compose work and check |
| --- | --- |
| Main | Check the four tabs, two creation choices and secondary links below against the navigation map. No extra app route. |
| TabBar | Floating 64 dp capsule with selected tint and round Add. Inspect phone captures in Russian for clipping and bottom insets. |
| Today | Blue focus card, dated progress and strike-through for completed work. Check overdue actions separately. |
| Plan | Day emphasis, calendar density and status marks. Check the Russian month at 390 × 844 dp. |
| QuickAdd | Coordinated sheet and distinct icon tiles for Action and Goal. Action-preview shows the confirmable phrase fields. |
| Inbox | Undated count, capture, status pill and clearance for the full editor button. |
| Search | Clear action, filter and result hierarchy. Verify the library action survives a filter round-trip. |
| Projects | Named lists use the Project relation. Group finished one-off lists separately. Repeats stay open. Check selection and counts on List-detail. |
| Goals | Area markers, library accents and counts. Keep library navigation available. |
| GoalForm | Grouped inputs and collapsible extra fields. Check deadline, target and unit while editing. |
| GoalDetail | Forecast accent and actual five-week series with compact layout. Keep the linked history reachable. |
| Activities | Library tiles and recorded period counts. No duration inferred from session count. |
| Habits | Library icons and seven-day records. Preserve the existing detail path. |
| Activity | Adaptive session controls and linked goal accents. Check session edit and deletion. |
| Timer | Adaptive circular clock. Check paused state, minimize, restart and reviewed save. |
| History | Flexible status row. Check recorded value in editor. |
| Progress | Execution breakdown, trend and drill-down cues. Keep period and category controls. |
| PersonalHistory | Year totals and passive skill time. Verify duplicate sources count once. |
| WeeklyReview | Advice heading and week controls. Check the year boundary and next week. |
| Settings | Grouped preferences, theme choices and notification switch. Check language after restart. |
| LifePlan | Vision card and distribution of recorded weekly minutes. Keep current reporting period. |
| LifeArea | Grouped goals and associated actions. No invented monthly metrics. |
| Vision | Multiline editor reached through the whole-life card. |
| Auth | Brand and entry hierarchy. Source/build review only on local CI. |

The approved two choices, local-only sign-in bypass, real measurement periods and review before timer save take precedence over conflicting examples. Manual physical-device and connected sign-in review remain separate.
