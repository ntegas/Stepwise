# Stepwise

An Android app for deeds, lists and goals. A deed can have a day, a time, a repeat, a timer, steps and a goal it helps.
It works fully on the phone, without an account and without the internet.

- What it does: [`PRODUCT_CANON.md`](PRODUCT_CANON.md)
- How it is built: [`ARCHITECTURE.md`](ARCHITECTURE.md)
- What is ready: [`PROJECT_STATE.md`](PROJECT_STATE.md)

```bash
./gradlew :app:assembleDevDebug   # an installable file in app/build/outputs/apk/dev/debug
./gradlew build                   # everything with tests and code checks
```

Needs JDK 21 and the Android SDK with platform 37 (`sdk.dir` in `local.properties`).
