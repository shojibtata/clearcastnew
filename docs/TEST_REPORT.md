# Verification report

| Check | Result |
|---|---|
| Pure-Kotlin core logic (dates, Hijri/Bangla calendar, prayer times, parsers, finance math) | Run on a JVM during development |
| Kotlin syntax of every source file | Passed (embedded Kotlin parser, no errors) |
| Project imports resolve to declared symbols | Passed (generated `R` and `BuildConfig` excluded) |
| Holiday data 2026/2027 | Checked against the published government list during development |
| Android compile (AGP 8.7.3, Kotlin 2.0.21) | **Not run here** — runs in the GitHub Actions build |
| On-device behaviour (permissions, sensors, widget, alarms) | **Not run here** — needs a real phone |

Recommended first-run checks on the phone: onboarding → location → Home weather → add a to-do with a reminder → Islamic prayer times vs your mosque timetable →
compass (calibrate with a figure-8) → QR scan → One-Click Cleanup summary → backup and restore.
