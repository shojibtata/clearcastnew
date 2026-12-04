# NOVA ONE v1.1 — work split contract (internal)

Read `docs/DEV_CONTRACT.md` first (stack, hygiene, foundation API, product rules). Everything there still applies, plus the rules below.
Nothing can be compiled here: CI compiles later. Write conservative Kotlin, double-check every import and every API signature by READING the existing source (never guess a signature). Run `docs/syncheck.sh <your files>` before reporting (silence = clean).
Do NOT run git, do NOT edit anything outside your ownership list, do NOT edit `AndroidManifest.xml`, `app/build.gradle.kts`, `ui/NovaRoot.kt`, `ui/Theme.kt`, `ui/Components.kt`, `ui/Features.kt` (the integrator owns them and is rewriting Theme/Components for the new look right now — keep using their existing public names/signatures: `GlassCard`, `ScrollScreen`, `ScreenHeader`, `SectionHeader`, `NovaButton`, `NovaField`, `Pill`, `Segmented`, `SwitchRow`, `NovaDialog`, `ConfirmDialog`, `DatePickerButton`, `StatTile`, `tr`, `nn`, `NovaColors.*`). If you need something added there, say so in your report.

## New look rules (user's request — every screen must follow)
* The live weather scene is drawn behind EVERYTHING, full screen, always running. So: NO opaque backgrounds anywhere (no `Surface`/`Card`/`Scaffold` fill, no solid `background(...)`). Use `GlassCard` (becoming near-transparent with a bright colourful rim) or no container at all. Prefer thin pill/outline shapes over bars.
* Text is bright and colourful. The theme's typography styles already carry distinct bright colours and a soft shadow, so DO NOT hard-code `Color.White`/black text. When you want extra variety use `NovaColors.*` (cyan, pink, gold, lime, orange, violet …) — different labels/values in different bright colours, but harmonious. Meaning colours (gain green / loss red) stay.
* Text fields: use `NovaField` or `OutlinedTextField` with transparent container and bright borders.
* Dialogs/sheets keep a semi-opaque dark glass body (readability) — use `NovaDialog`.

## Scene engine contract (agent A implements; agents D and the integrator consume it)
Package `com.novaone.app.ui.scene`, directory `ui/scene/`.
```kotlin
data class SceneState(
    val sky: com.novaone.app.core.Sky,   // CLEAR PARTLY CLOUDY DRIZZLE RAIN HEAVY_RAIN STORM FOG HAZE SNOW
    val night: Boolean,
    val twilight: Float = 0f,            // 0..1 dawn/dusk blend (WxMap.twilight)
    val windKmh: Float = 6f,
    val tempC: Float = 25f,
    val seed: Int = 7
)
fun sceneStateOf(wx: com.novaone.app.core.Wx): SceneState
fun sceneStateOf(code: Int, isDay: Boolean, windKmh: Double, visibilityM: Double?, tempC: Double = 25.0, twilight: Float = 0f): SceneState
object VillageScene {
    /** Stateless: everything animated is a pure function of (st, t). t = seconds, continuous. Safe to call from any thread (guard caches). */
    fun draw(canvas: android.graphics.Canvas, w: Int, h: Int, st: SceneState, t: Float, quality: Int = 2)
}
// quality 2 = full screen (all effects), 1 = card (reduced particles/detail), 0 = widget frame (cheap, small bitmap)
@androidx.compose.runtime.Composable
fun VillageSceneView(st: SceneState, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, quality: Int = 2, fps: Int = 60)
```
`ui/screens/WeatherBackground.kt` keeps `@Composable fun WeatherBackground(info: BackdropInfo, anim: String, modifier: Modifier = Modifier)` (called by NovaRoot) and just delegates to `VillageSceneView`.

## Added scene API (agent A also provides; integrator + others consume)
```kotlin
// ui/scene/SceneTone.kt
object SceneTone { val brightness: kotlinx.coroutines.flow.MutableStateFlow<Float> }  // 0 = dark scene .. 1 = bright scene; updated continuously by WeatherBackground (day clear ~0.9, storm/night ~0.1, gallery photo = sampled luminance)
```
SceneState also gets `tiltX: Float = 0f, tiltY: Float = 0f` (-1..1, device-tilt parallax; VillageSceneView reads the accelerometer/rotation sensor itself, smoothed, and unregisters when not shown). Layers shift by depth (far hills barely, near trees most) = "live depth effect".

## Shared helpers the integrator adds to ui/Components.kt (use them; they exist by build time)
* `@Composable fun VoiceMic(onResult: (String) -> Unit)` — small mic IconButton that opens the system speech recogniser (language follows app language) and returns the spoken text.
* `NovaField(...)` gets a built-in mic automatically (new optional param `voice: Boolean = true`; existing parameters unchanged). Use `NovaField` for every text input so voice input works everywhere; for a raw `OutlinedTextField` add `trailingIcon = { VoiceMic { spoken -> value = spoken } }`. Numeric/date/mobile-number fields should pass `voice = false` unless speech makes sense (names, descriptions, search: yes).

## Ownership (only touch your own files)
* **A — scene & backgrounds**: `ui/scene/*` (new), `ui/screens/WeatherBackground.kt`, plus small insertions in `ui/screens/Weather.kt`: (1) a "Preview scene" chip row (Clear day / Cloudy / Rain / Storm / Snow / Fog / Night / Windy) that overrides the live scene until cleared, (2) a "Background" button opening a dialog: Live village scene (default) · built-in themes (procedurally drawn on Canvas, no image files: e.g. Village, Mountain lake, Desert dunes, Aurora night, Tropical beach, Sunset city skyline, Snowy pines, Bamboo forest — all weather-reactive) · "Pick from gallery" (ActivityResultContracts.PickVisualMedia or GetContent; copy the picked image into `filesDir/bg/custom.jpg` downscaled to max 2400px; weather effects (rain/snow/lightning/clouds/sun glow) drawn OVER the photo) · Reset. Persist the choice with your own DataStore keys via `context.app.prefs` (`put/stringOrNull/...` — read Prefs.kt). `WeatherBackground` reads that choice itself.
* **B1 — Nitol core**: `ui/nitol/NitolHub.kt`, `NitolDelivery.kt`, `NitolBrokers.kt`, `NitolCompetition.kt`, `NitolSettings.kt`, `NitolStore.kt`, `core/BdGeo.kt` (+ asset JSON), `core/Xlsx.kt`, `data/Db.kt` (add entities/DAO + migration 1→2 ONLY; never destroy data; version 2; keep every existing line working).
* **B2 — Nitol catalog & comparison**: `ui/nitol/NitolCatalog.kt`, `NitolCompare.kt`, `NitolPdf.kt`, `NitolImages.kt`. Metadata in JSON files under `filesDir/nitol/` (NOT in Room, to avoid Db.kt conflicts).
* **B3 — Nitol area information** (spawned later): `ui/nitol/NitolArea*.kt`, `core/GeoRender*.kt`, assets for geo data.
* **C — Ramadan/adhan/sounds + Islamic layout**: `notify/*`, `ui/screens/Islamic.kt`, `ui/screens/Settings.kt`, `data/Prefs.kt`, `core/PrayerTimes.kt`, new `notify/AdhanService.kt`.
* **D — widgets + world clock**: `widget/*`, `res/layout/widget_*.xml`, `res/xml/widget_*.xml`, `res/drawable/widget_*`, `ui/screens/WorldClock.kt`.
* **E — assistants bridge**: `assistant/*` (new), `ui/screens/Assistants.kt` (new, entry `AssistantsScreen(nav)`, route `assistants`), `MainActivity.kt`, `res/xml/shortcuts.xml` (new).
* **F — backup, daily sync, security**: `backup/*` (new), `security/*` (new), `ui/screens/Backup.kt` (entry `BackupScreen(nav)`, route `backup`), `ui/screens/Security.kt` (entry `SecurityScreen(nav)`, route `security`).
* **Integrator (me)**: DSE fix (`data/Repos.kt` DseRepo, `core/Parsers.kt`), Theme/Components/NovaRoot/Features, Home tech-news card, manifest, gradle, CI, `ui/screens/Finance*.kt`, `HomeCards.kt`, `Home.kt`, `Tools.kt`.

## Nitol routes (integrator wires these in NovaRoot; bottom tab `nitol` sits next to Home)
`nitol` → `NitolHubScreen(nav)` (B1) with SIX big 3D buttons: Tata Vehicle Delivery Customers Data (`nitol/delivery` → `NitolDeliveryScreen`, B1), Brokers Data (`nitol/brokers` → `NitolBrokersScreen`, B1), Competition Customers Data (`nitol/competition` → `NitolCompetitionScreen`, B1), Area Information (`nitol/area` → `NitolAreaScreen`, B3), Product Catalog (`nitol/catalog` → `NitolCatalogScreen`, B2), Competition Product Comparison (`nitol/compare` → `NitolCompareScreen`, B2); gear → `nitol/settings` → `NitolSettingsScreen` (B1: manage segments/models; links to `nitol/catalog/manage` → `NitolCatalogManageScreen` (B2) for uploading model photos/catalog images). All composables are `fun X(nav: NavController)` in package `com.novaone.app.ui.nitol`.
Shared API written by B1 in `NitolStore.kt`, used by B2/B3:
```kotlin
data class TataModel(val segment: String, val model: String) { val key: String get() = "$segment|$model" }
object NitolStore {
    suspend fun segments(ctx: android.content.Context): List<String>                       // seeded from assets/nitol/tata_models.tsv, order kept, + user additions
    suspend fun models(ctx: android.content.Context, segment: String? = null): List<TataModel>
}
```
Assets already in the repo: `assets/nitol/tata_models.tsv` (the user's segment/model table; '#' lines are comments; order: CONSTRUCK, MCV TRUCK, BUS, LCV TRUCK, ICV TRUCK, PICKUP, SCV) and `assets/nitol/visiting_card.jpg` (the user's visiting card, 2576×1378 — B2 stamps it at the bottom of every Tata catalog PDF page). The user is Md. Hashibur Rahman (Shajib), Assistant Manager (Sales & Marketing), Nitol Motors Ltd.

## Manifest entries the integrator pre-adds (use exactly these names)
Permissions: FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, WAKE_LOCK. Service `.notify.AdhanService` (exported=false, foregroundServiceType=mediaPlayback). MainActivity gets intent-filters: VIEW scheme `novaone` (any host), SEND `text/plain`, PROCESS_TEXT `text/plain`, and `<meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/>`. Orientation becomes auto-rotate (landscape shows a left navigation rail + content on the right; the integrator does that in NovaRoot — your screens must simply work in both orientations: scrollable content, no fixed heights that break in landscape). If you need any other manifest entry, list the exact XML in your report.

## Final report (≤ 250 words)
1) files written/changed + entry points, 2) what the integrator must wire/add, 3) permissions/manifest XML needed, 4) honest limitations, 5) APIs you were unsure about (so CI errors can be fixed fast).

---
# v1.1 ADDENDUM (second user message) — read this too

## Extra agents and ownership (in addition to the table above)
* **F — backup/security/tech-news**: `ui/screens/BackupSecurity.kt` (entry `BackupSecurityScreen(nav)`, route `backup`), `ui/screens/TechNews.kt` (entry `@Composable fun TechNewsCard(nav: NavController)` for the Home screen), `data/TechNewsRepo.kt`, `notify/BackupWorker.kt`, `data/BackupManager.kt`, `data/AppPin.kt`.
* **G — Nitol "Area Information"**: `core/BdGeo.kt` (ALL district/upazila/union data + API below), `ui/nitol/NitolArea*.kt`, `app/src/main/assets/geo/*`, rendering code (maps → PNG/PDF).
* **H — Nitol "Product Catalog" + "Competition Product Comparison"**: `ui/nitol/NitolCatalog*.kt`, `ui/nitol/NitolCompare*.kt`, `core/PdfBuilder.kt`, `data/NitolMedia.kt`. No Room changes (see below).
* **I — DSE prices**: `data/Repos.kt` (DseRepo + QuoteSnapshot ONLY), `core/Parsers.kt` (DSE parts), `ui/screens/Finance.kt`, `FinanceParts.kt`, `HomeCards.kt` (only DSE-related lines).
* B's Nitol work now covers: hub (6 big buttons), Tata deliveries, Brokers, Competition customers, "Nitol settings" (segments/models manager). See B's brief.

## Shared APIs between Nitol agents (EXACT names)
Room entities written by **B** in `data/Db.kt` (added in migration 1→2; B also adds them to `@Database(entities=…)` and DAO functions to `NovaDao`):
```kotlin
@Entity(tableName = "nitol_segment") data class NitolSegment(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val sort: Int = 0)
@Entity(tableName = "nitol_model", indices = [Index("segmentId")]) data class NitolModel(@PrimaryKey(autoGenerate = true) val id: Long = 0, val segmentId: Long, val name: String, val sort: Int = 0)
// NovaDao: fun nitolSegments(): Flow<List<NitolSegment>>; suspend fun nitolSegmentsOnce(): List<NitolSegment>; fun nitolModels(): Flow<List<NitolModel>>; suspend fun nitolModelsOnce(): List<NitolModel>
```
Segment/model are seeded from `assets/nitol/tata_models.tsv` (idempotent, first run) and editable by the user.
**H** keeps its own data as files under `context.filesDir/nitol_media/` (JSON index + copied JPEG/PNG images) — never Room. Models are referenced by `NitolModel.id` plus name.
Visiting card (for catalog pages): `assets/nitol/visiting_card.jpg` (2576×1378 JPEG, already in the repo; the user's own card).

**G** BdGeo API in `com.novaone.app.core` (B and H consume it; names are stable keys):
```kotlin
data class BdDistrict(val id: Int, val en: String, val bn: String, val division: String)
data class BdUpazila(val id: Int, val districtId: Int, val en: String, val bn: String)
data class BdUnion(val id: Int, val upazilaId: Int, val en: String, val bn: String)
object BdGeo {
    fun districts(ctx: android.content.Context): List<BdDistrict>              // all 64, sorted by English name
    fun upazilas(ctx: android.content.Context, districtId: Int): List<BdUpazila>
    fun upazilasByDistrictEn(ctx: android.content.Context, districtEn: String): List<BdUpazila>
    fun unions(ctx: android.content.Context, upazilaId: Int): List<BdUnion>
}
```
Cheap after first call (parse assets once, cache in memory; callers may use it on the main thread only for small lists — heavy loading must happen on first call from `Dispatchers.IO` — provide `suspend fun warm(ctx)`).

Navigation routes (integrator registers; every entry is `@Composable fun X(nav: NavController)` in package `com.novaone.app.ui.nitol` unless noted):
`nitol` NitolHubScreen (B) · `nitol_tata` NitolTataScreen (B) · `nitol_broker` NitolBrokerScreen (B) · `nitol_comp` NitolCompScreen (B) · `nitol_settings` NitolSettingsScreen (B; segments/models manager + links to catalog admin) · `nitol_area` NitolAreaScreen (G) · `nitol_catalog` NitolCatalogScreen (H) · `nitol_catalog_admin` NitolCatalogAdminScreen (H; pick model → upload ≤3 model photos + ≤6 catalog images) · `nitol_compare` NitolCompareScreen (H; also contains the "add competitor model + ≤9 images" UI) · `backup` BackupSecurityScreen (F, package `ui.screens`) · `assistants` AssistantsScreen (E, package `ui.screens`).
B's hub opens the others with `nav.go("<route>")` (import com.novaone.app.ui.go).

## Theme / look additions (integrator implements; agents just obey)
* Text palette adapts automatically to how bright the background is (typography colours switch between neon-on-dark and deep-vivid-on-bright). Never hard-code white/black text. Meaning colours (gain/loss) excepted.
* Scene engine additions (A): `object SceneInfo { val brightness: kotlinx.coroutines.flow.StateFlow<Float> }` (0 = dark background … 1 = bright background), updated live by `WeatherBackground`/`VillageSceneView` from sky/night state or, for a user photo, its sampled luminance.
* **All text inputs must use `NovaField`** (it gets a built-in microphone button for voice input — integrator adds that inside NovaField). Do not use bare `OutlinedTextField`/`TextField`.
* Buttons: bright, colourful, "3D" look (vertical gradient, bright top highlight, soft coloured glow/shadow, thin bright rim) — `NovaButton`/`Pill` will get that look; for big feature buttons (Nitol hub etc.) write your own 3D-style composables as private code in your file.
* Nitol brand colours: Nitol red `Color(0xFFD7261E)` (red oval with white "N" logo), Tata blue `Color(0xFF1B64A8)`. The "Nitol Motors Ltd" hub header/button uses a glossy 3D red oval "N" like the real logo.
* Language: every UI string must be bilingual via `tr(en, bn)` / `pick(lang, en, bn)`; Bangla is the default UI language of this user. Bangla digits via `nn(...)`.
