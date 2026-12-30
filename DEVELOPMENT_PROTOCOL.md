# How code is structured

Core rule: if two places could give different answers, there must be one place.

1. Every rule of the product is in `:domain`, with a test. Screens show results and never compute a business number.
2. All writes go through `Store.update` with changes made by an engine. No screen, widget or receiver writes on its own.
3. App, widget and notification use the same `Actions`. An action from outside carries only ids and is checked again.
4. `Planner` is the only builder of a day. `Progress` and `TimeSpent` are the only sources of goal numbers and time.
5. The date, time zone and ids are passed in. `Clock.System` is read in one place in `:app`.
6. States and kinds are enums or sealed types, never strings.
7. A change that touches several records is one list of changes, so it is saved whole or not at all. Doing it twice must not
   count twice.
8. Colors, sizes and type come from `design`. A part used on two screens becomes a shared component.
9. User texts are in resources in Russian and English, with plurals. Dates, numbers and money are formatted in one file.
   The person's own text is never declined, translated or cut without another way to read it.
10. Routes are declared in one file; the widget and notifications open the same routes.
11. Notification channels, ids and alarms are in one place.
12. Heavy work is off the main thread; long lists are lazy.
13. One version catalog. A library is added when it is used and passes `docs/security/DEPENDENCY_POLICY.md`.
14. No secrets in the repository. No user text in logs.
15. Before a push: `./gradlew build`, then look at the CI result (`ANTI_ERROR_STANDARD.md`).
16. A significant decision is one file in `ADR/`. Documents and code change together.
