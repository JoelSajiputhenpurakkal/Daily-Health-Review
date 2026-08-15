# Day in Review

An Android app that quietly reads your day — body metrics, calendar and screen time — and writes you
**one paragraph** about it every night at 22:00.

> Slept 7h 20m (11:40 PM to 7:00 AM) — a solid night. You had 4 scheduled events totalling 3h 30m, the
> longest being "Design sync" at 11:00 AM. You walked 9,412 steps (7.1 km) — a properly active day.
> Average heart rate sat at 74 bpm. Screen time came to 4h 12m, 1h 48m of it in YouTube alone (43%).
> You picked the phone up 62 times.

Everything runs on-device. No account, no server, no API key, nothing uploaded.

## Where the data comes from

| Source | API | Notes |
| --- | --- | --- |
| Steps, sleep, heart rate, distance, calories, workouts | **Health Connect** (`androidx.health.connect`) | Any wearable that writes to Health Connect works |
| Today's events and meeting hours | **Calendar Provider** (`CalendarContract.Instances`) | Reads whatever calendars are already on the phone |
| Screen time, unlocks, top apps | **UsageStatsManager** | Foreground events are replayed, so numbers match Digital Wellbeing |

### Using a Huawei band

Huawei Health has no open API for third-party apps (Health Kit needs an approved Huawei developer
account). The working path is to mirror it:

1. Install **Health Sync** from the Play Store.
2. In Health Sync, choose *Huawei Health* as the source and *Health Connect* as the destination.
3. Enable steps, sleep, heart rate and workouts, and let it do its first sync.
4. Open Day in Review and grant health access — the band's numbers now show up.

Anything else that writes to Health Connect (Samsung Health, Fitbit, Google Fit, Garmin via Health Sync)
works exactly the same way.

## Permissions

- **Health Connect** — read steps, sleep, heart rate, distance, calories, exercise.
- **Calendar** — read-only, runtime prompt.
- **Usage access** — special permission, granted in Settings; the app opens the right page for you.
- **Notifications** — to deliver the nightly paragraph.

## How the summary is written

`SummaryComposer` is rule-based and offline: it only mentions metrics it actually measured, and it
judges them rather than listing them (sleep against 7h, steps against 8k/12k, screen time against your
top app's share) before closing with one suggestion when the day's numbers clearly interact — e.g.
short sleep plus heavy evening screen time.

## Nightly delivery

A `PeriodicWorkRequest` (WorkManager) fires at 22:00, rebuilds the day and posts a big-text
notification. A boot receiver re-arms it after a restart. "Preview tonight's notification" in the app
fires the same code path immediately.

## Build

```bash
./gradlew assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
./gradlew lint
```

Requires JDK 17 and the Android SDK (compileSdk 35, minSdk 29 — Android 10 and up).

Install the APK with `adb install -r app-debug.apk`, or copy it to the phone and open it (allow
"install unknown apps" for your file manager).
