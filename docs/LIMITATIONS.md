# Honest limitations

* **Not compiled in the authoring environment.** The code was syntax-checked and its core logic unit-tested on a JVM, but the Android build and on-device run happen in your first CI build. Expect that first build may report a few compile errors; send the build log and they get fixed.
* **Other apps' cache** cannot be cleared by a normal app. One-Click Cleanup cleans NOVA ONE's own cache and strictly-identified temporary files; for other apps it shows cache sizes (with Usage access) and opens App info / Samsung Device Care.
* **Temporary-file scan** needs "All files access". Only `.tmp/.temp/.part/.crdownload` files untouched for 3+ days and gallery `.thumbnails` caches are eligible. Everything else is preserved.
* **Android/data and Android/obb** are blocked by Android 11+ and are never read.
* **DSE prices, dividends and news** come from public pages/feeds and are best-effort; if a source changes or is unreachable the app shows "unavailable" rather than inventing data. Dividend with no announcement shows "DIVIDEND NOT ANNOUNCED".
* **Weather** comes from Open-Meteo. Official weather warnings are not available as a feed, so advisories are derived from forecast values and labelled as such.
* **Hijri date** is calculated and can differ by a day from the local moon sighting; use the offset setting.
* **Azan audio** is not bundled; choose a sound in Islamic settings.
* **Scanners** use Google Play services' on-device scanners (the first use may download a module).
* **Speed test** uses Cloudflare's public test endpoints and consumes mobile data.
* Battery health/temperature are shown only when the phone reports them.
