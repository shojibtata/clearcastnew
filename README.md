# NOVA ONE — Your World. Your Phone. One App.

Android super app (Kotlin, Jetpack Compose, Material 3) in Bengali and English: customizable Home with Bengali weekday under every date,
official Bangladesh government holiday calendar, DSE finance dashboard, weather with animated background and widget, Islamic companion,
compass, scanners, file/storage tools with One-Click Cleanup, expense tracker, calendar/reminders, to-do, notifications, backup/restore and app lock.

## Build
* Requirements: JDK 17, Android SDK 35. `./gradlew assembleRelease` → `app/build/outputs/apk/release/`.
* CI: `.github/workflows/build.yml` builds a signed APK and attaches it to a GitHub Release.
* minSdk 26, targetSdk 35. Package `com.novaone.app`.

## Configuration
* `NOVA_HOLIDAY_URL` (optional, env at build time): URL template containing `{year}` for refreshing the holiday list. Empty = bundled 2026/2027 data only.
* Signing: `keystore/nova-one.jks` (a project-specific key). Keep the repository **private** — anyone holding the key can sign updates for the app.

## Layout
`core/` pure logic (dates, prayer times, parsing, weather mapping) · `data/` Room + DataStore · `notify/` alarms, notifications, workers ·
`widget/` home-screen widget · `ui/` theme, components, navigation and all screens.
