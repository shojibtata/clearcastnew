package com.novaone.app.ui.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.novaone.app.BuildConfig
import com.novaone.app.app
import com.novaone.app.core.DHAKA
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.NovaDb
import com.novaone.app.data.Prefs
import com.novaone.app.data.settingsStore
import com.novaone.app.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

private fun setPrefsJson(m: Map<Preferences.Key<*>, Any>): String {
    val o = JSONObject()
    for ((k, v) in m) {
        val e = JSONObject()
        when (v) {
            is Boolean -> e.put("t", "b").put("v", v)
            is Int -> e.put("t", "i").put("v", v)
            is Long -> e.put("t", "l").put("v", v)
            is Float -> e.put("t", "f").put("v", v.toDouble())
            is Double -> e.put("t", "d").put("v", v)
            is String -> e.put("t", "s").put("v", v)
            is Set<*> -> e.put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
            else -> continue
        }
        o.put(k.name, e)
    }
    return o.toString()
}

private suspend fun restorePrefsJson(ctx: Context, json: String) {
    val o = JSONObject(json)
    ctx.settingsStore.edit { p ->
        p.clear()
        for (name in o.keys()) {
            val e = o.getJSONObject(name)
            when (e.getString("t")) {
                "b" -> p[booleanPreferencesKey(name)] = e.getBoolean("v")
                "i" -> p[intPreferencesKey(name)] = e.getInt("v")
                "l" -> p[longPreferencesKey(name)] = e.getLong("v")
                "f" -> p[floatPreferencesKey(name)] = e.getDouble("v").toFloat()
                "d" -> p[doublePreferencesKey(name)] = e.getDouble("v")
                "s" -> p[stringPreferencesKey(name)] = e.getString("v")
                "ss" -> {
                    val a = e.getJSONArray("v")
                    p[stringSetPreferencesKey(name)] = (0 until a.length()).map { a.getString(it) }.toSet()
                }
            }
        }
    }
}

private fun permOk(ctx: Context, p: String) = utilHas(ctx, p)

@Composable
fun SettingsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val scope = rememberCoroutineScope()

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    var place by remember { mutableStateOf(false) }
    var alpha by remember(s.widgetAlpha) { mutableFloatStateOf(s.widgetAlpha.toFloat()) }
    var commission by remember { mutableStateOf(if (s.commissionPct == 0.0) "" else s.commissionPct.toString()) }
    var url by remember { mutableStateOf(s.holidayUrl) }
    var pendingBirthday by remember { mutableStateOf("") }
    var restoreFile by remember { mutableStateOf<File?>(null) }
    var eraseAsk by remember { mutableStateOf(false) }
    var eraseText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val which = pendingBirthday
        pendingBirthday = ""
        if (ok) {
            app.save { if (which == "contacts") put(Prefs.CONTACT_BDAY, true) else put(Prefs.CAL_BDAY, true) }
        } else {
            ctx.toast(pick(lang, "Permission denied — the option stays off.", "অনুমতি দেওয়া হয়নি — অপশনটি বন্ধ থাকবে।"))
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = withContext(Dispatchers.IO) {
                    try {
                        NovaDb.get(ctx).openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
                        val prefsJson = setPrefsJson(ctx.settingsStore.data.first().asMap())
                        val out = ctx.contentResolver.openOutputStream(uri) ?: return@withContext false
                        ZipOutputStream(out).use { z ->
                            val db = ctx.getDatabasePath(NovaDb.FILE)
                            z.putNextEntry(ZipEntry("nova.db"))
                            db.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                            z.putNextEntry(ZipEntry("settings.json"))
                            z.write(prefsJson.toByteArray(Charsets.UTF_8))
                            z.closeEntry()
                        }
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                busy = false
                ctx.toast(if (ok) pick(lang, "Backup saved.", "ব্যাকআপ সংরক্ষিত হয়েছে।") else pick(lang, "Backup failed.", "ব্যাকআপ ব্যর্থ হয়েছে।"))
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val f = withContext(Dispatchers.IO) {
                    try {
                        val tmp = File(ctx.cacheDir, "restore.zip")
                        ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                        ZipFile(tmp).use { z -> if (z.getEntry("nova.db") != null) tmp else null }
                    } catch (e: Exception) {
                        null
                    }
                }
                busy = false
                if (f == null) ctx.toast(pick(lang, "This is not a NOVA ONE backup.", "এটি NOVA ONE ব্যাকআপ ফাইল নয়।")) else restoreFile = f
            }
        }
    }

    ScrollScreen(title = pick(lang, "Settings", "সেটিংস"), onBack = null) {
        // ---- language & look
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
            SectionHeader(pick(lang, "Language", "ভাষা"))
            Segmented(listOf("বাংলা", "English"), if (lang == "bn") 0 else 1, { i -> app.save { put(Prefs.LANG, if (i == 0) "bn" else "en") }; app.reschedule() })
            SectionHeader(pick(lang, "Theme", "থিম"))
            val themes = listOf("system", "light", "dark")
            Segmented(
                listOf(pick(lang, "System", "সিস্টেম"), pick(lang, "Light", "হালকা"), pick(lang, "Dark", "গাঢ়")),
                themes.indexOf(s.theme).coerceAtLeast(0), { i -> app.save { put(Prefs.THEME, themes[i]) } }
            )
            SectionHeader(pick(lang, "Weather animation", "আবহাওয়া অ্যানিমেশন"))
            val modes = listOf("full", "reduced", "off")
            Segmented(
                listOf(pick(lang, "Full", "পূর্ণ"), pick(lang, "Reduced", "কম"), pick(lang, "Off", "বন্ধ")),
                modes.indexOf(s.anim).coerceAtLeast(0), { i -> app.save { put(Prefs.ANIM, modes[i]) } }
            )
            SectionHeader(pick(lang, "Widget transparency", "উইজেটের স্বচ্ছতা") + " · " + com.novaone.app.core.Fmt.num(lang, "${alpha.roundToInt()}%"))
            Slider(alpha, { alpha = it }, valueRange = 10f..100f, onValueChangeFinished = {
                val v = alpha.roundToInt()
                app.save { put(Prefs.WIDGET_ALPHA, v) }
                app.reschedule()
            })
        }

        // ---- location & regional
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.cyan) {
            SectionHeader(pick(lang, "Location", "অবস্থান"))
            Text(s.placeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            MutedText(pick(lang, "Used for weather, prayer times and compass true north.", "আবহাওয়া, নামাজের সময় ও কম্পাসের প্রকৃত উত্তরের জন্য ব্যবহৃত।"))
            NovaButton(pick(lang, "Change location", "অবস্থান পরিবর্তন"), { place = true }, Modifier.fillMaxWidth(), tonal = true)
            SectionHeader(pick(lang, "Week starts on", "সপ্তাহ শুরু"))
            val ws = listOf(6, 7, 1)
            Segmented(
                listOf(pick(lang, "Saturday", "শনিবার"), pick(lang, "Sunday", "রবিবার"), pick(lang, "Monday", "সোমবার")),
                ws.indexOf(s.weekStart).coerceAtLeast(0), { i -> app.save { put(Prefs.WEEK_START, ws[i]) } }
            )
        }

        // ---- finance
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.green) {
            SectionHeader(pick(lang, "Money & finance", "অর্থ ও ফাইন্যান্স"))
            NovaField(s.currency, { v -> app.save { put(Prefs.CURRENCY, v.take(4)) } }, pick(lang, "Currency symbol", "মুদ্রার চিহ্ন"))
            NovaField(
                commission,
                { v ->
                    commission = v
                    val d = v.toDoubleOrNull()
                    if (v.isBlank()) app.save { put(Prefs.COMMISSION, 0.0) } else if (d != null && d in 0.0..10.0) app.save { put(Prefs.COMMISSION, d) }
                },
                pick(lang, "Broker commission % (used in all-inclusive cost)", "ব্রোকারেজ কমিশন % (মোট খরচে ধরা হয়)"),
                keyboard = KeyboardType.Decimal
            )
            SwitchRow(pick(lang, "Share news updates", "শেয়ারের সংবাদ হালনাগাদ"), s.newsOn, { v -> app.save { put(Prefs.NEWS_ON, v) } })
        }

        // ---- birthdays
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink) {
            SectionHeader(pick(lang, "Birthdays & events", "জন্মদিন ও ইভেন্ট"))
            MutedText(pick(lang, "Read-only. Data never leaves this phone.", "শুধু পড়া হয়। তথ্য এই ফোনের বাইরে যায় না।"))
            SwitchRow(pick(lang, "Birthdays from Contacts", "কন্টাক্টস থেকে জন্মদিন"), s.contactBirthdays, { on ->
                if (!on) app.save { put(Prefs.CONTACT_BDAY, false) }
                else if (permOk(ctx, Manifest.permission.READ_CONTACTS)) app.save { put(Prefs.CONTACT_BDAY, true) }
                else { pendingBirthday = "contacts"; permLauncher.launch(Manifest.permission.READ_CONTACTS) }
            })
            SwitchRow(pick(lang, "Birthdays from Calendar", "ক্যালেন্ডার থেকে জন্মদিন"), s.calendarBirthdays, { on ->
                if (!on) app.save { put(Prefs.CAL_BDAY, false) }
                else if (permOk(ctx, Manifest.permission.READ_CALENDAR)) app.save { put(Prefs.CAL_BDAY, true) }
                else { pendingBirthday = "calendar"; permLauncher.launch(Manifest.permission.READ_CALENDAR) }
            })
        }

        // ---- shortcuts
        GlassCard(Modifier.fillMaxWidth()) {
            SectionHeader(pick(lang, "More settings", "আরও সেটিংস"))
            NovaButton(pick(lang, "Prayer & Islamic settings", "নামাজ ও ইসলামিক সেটিংস"), { nav.go("islamic") }, Modifier.fillMaxWidth(), tonal = true)
            NovaButton(pick(lang, "Notification centre", "নোটিফিকেশন কেন্দ্র"), { nav.go("notifications") }, Modifier.fillMaxWidth(), tonal = true)
            NovaButton(pick(lang, "Customize Home, Tools & tabs", "হোম, টুলস ও ট্যাব কাস্টমাইজ"), { nav.go("customize") }, Modifier.fillMaxWidth(), tonal = true)
        }

        // ---- holiday feed
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.red) {
            SectionHeader(pick(lang, "Government holiday data", "সরকারি ছুটির তথ্য"))
            MutedText(pick(lang, "Official lists for 2026 and 2027 are built in. An optional online feed can bring newer official lists (use {year} in the address).", "২০২৬ ও ২০২৭ সালের সরকারি তালিকা অ্যাপে আছে। চাইলে অনলাইন ফিড থেকে নতুন তালিকা আনা যায় (ঠিকানায় {year} ব্যবহার করুন)।"))
            NovaField(url, { v -> url = v; app.save { put(Prefs.HOLIDAY_URL, v.trim()) } }, pick(lang, "Feed address (https)", "ফিডের ঠিকানা (https)"), keyboard = KeyboardType.Uri)
            NovaButton(pick(lang, "Check for update now", "এখনই হালনাগাদ দেখুন"), {
                if (!url.trim().startsWith("https://")) {
                    ctx.toast(pick(lang, "Enter an https feed address first.", "আগে https ফিডের ঠিকানা দিন।"))
                } else scope.launch {
                    busy = true
                    val y = todayBd().year
                    val n = try { app.holidays.refreshRemote(url.trim(), listOf(y, y + 1, y + 2)) } catch (e: CancellationException) { throw e } catch (e: Exception) { -1 }
                    busy = false
                    ctx.toast(when {
                        n < 0 -> pick(lang, "Could not reach the feed.", "ফিডে পৌঁছানো যায়নি।")
                        n == 0 -> pick(lang, "Already up to date.", "ইতিমধ্যে হালনাগাদ আছে।")
                        else -> pick(lang, "Holiday list updated.", "ছুটির তালিকা হালনাগাদ হয়েছে।")
                    })
                }
            }, Modifier.fillMaxWidth(), tonal = true, enabled = !busy)
        }

        // ---- security
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
            SectionHeader(pick(lang, "Security & privacy", "নিরাপত্তা ও গোপনীয়তা"))
            SwitchRow(pick(lang, "Lock app with fingerprint / screen lock", "ফিঙ্গারপ্রিন্ট / স্ক্রিন লক দিয়ে অ্যাপ লক"), s.biometric, { on ->
                if (!on) app.save { put(Prefs.BIOMETRIC, false) }
                else {
                    val auth = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    if (BiometricManager.from(ctx).canAuthenticate(auth) == BiometricManager.BIOMETRIC_SUCCESS) app.save { put(Prefs.BIOMETRIC, true) }
                    else ctx.toast(pick(lang, "Set up a screen lock or fingerprint in Android settings first.", "আগে অ্যান্ড্রয়েড সেটিংসে স্ক্রিন লক বা ফিঙ্গারপ্রিন্ট সেট করুন।"))
                }
            })
            MutedText(pick(lang, "Your data (portfolio, expenses, tasks, notes of scans) is stored only on this phone. The app has no ads, no analytics and no trackers. Internet is used only for weather, DSE prices, news and the holiday feed.", "আপনার তথ্য (পোর্টফোলিও, খরচ, করণীয়, স্ক্যান) শুধু এই ফোনে থাকে। অ্যাপে কোনো বিজ্ঞাপন, অ্যানালিটিক্স বা ট্র্যাকার নেই। ইন্টারনেট ব্যবহার হয় শুধু আবহাওয়া, ডিএসই দাম, সংবাদ ও ছুটির ফিডের জন্য।"))
        }

        // ---- permissions
        GlassCard(Modifier.fillMaxWidth()) {
            SectionHeader(pick(lang, "Permissions", "অনুমতি"))
            val permTick = tick
            val rows = ArrayList<Pair<String, Boolean>>()
            rows.add(pick(lang, "Notifications", "নোটিফিকেশন") to (permTick < 0 || Build.VERSION.SDK_INT < 33 || permOk(ctx, Manifest.permission.POST_NOTIFICATIONS)))
            rows.add(pick(lang, "Location", "অবস্থান") to (permOk(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) || permOk(ctx, Manifest.permission.ACCESS_FINE_LOCATION)))
            rows.add(pick(lang, "Contacts (birthdays)", "কন্টাক্টস (জন্মদিন)") to permOk(ctx, Manifest.permission.READ_CONTACTS))
            rows.add(pick(lang, "Calendar (birthdays)", "ক্যালেন্ডার (জন্মদিন)") to permOk(ctx, Manifest.permission.READ_CALENDAR))
            rows.add(pick(lang, "Microphone (voice notes)", "মাইক্রোফোন (ভয়েস নোট)") to permOk(ctx, Manifest.permission.RECORD_AUDIO))
            rows.add(pick(lang, "All-files access (cleanup, files)", "সব ফাইলের অ্যাক্সেস (ক্লিনআপ, ফাইল)") to (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()))
            val exact = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false) else true
            rows.add(pick(lang, "Exact alarms (prayer, reminders)", "নির্দিষ্ট সময়ের অ্যালার্ম (নামাজ, রিমাইন্ডার)") to exact)
            for ((n, ok) in rows) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(n, Modifier.weight(1f))
                    Text(if (ok) pick(lang, "Allowed", "অনুমোদিত") else pick(lang, "Off", "বন্ধ"), color = if (ok) NovaColors.up else NovaColors.orange, fontWeight = FontWeight.Bold)
                }
            }
            NovaButton(pick(lang, "Open app permission settings", "অ্যাপের অনুমতি সেটিংস খুলুন"), { utilOpenAppSettings(ctx) }, Modifier.fillMaxWidth(), tonal = true)
        }

        // ---- backup
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
            SectionHeader(pick(lang, "Backup & restore", "ব্যাকআপ ও রিস্টোর"))
            MutedText(pick(lang, "Saves your data and settings into one ZIP file that you choose the location of.", "আপনার তথ্য ও সেটিংস একটি ZIP ফাইলে সংরক্ষণ হয়; জায়গা আপনি বাছাই করবেন।"))
            NovaButton(pick(lang, "Create backup", "ব্যাকআপ তৈরি করুন"), {
                backupLauncher.launch("NOVA-ONE-backup-" + todayBd().toString() + ".zip")
            }, Modifier.fillMaxWidth(), enabled = !busy)
            NovaButton(pick(lang, "Restore from backup", "ব্যাকআপ থেকে রিস্টোর"), { restoreLauncher.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), tonal = true, enabled = !busy)
        }

        // ---- danger
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.red) {
            SectionHeader(pick(lang, "Danger zone", "ঝুঁকিপূর্ণ অংশ"))
            NovaButton(pick(lang, "Erase all app data", "অ্যাপের সব তথ্য মুছুন"), { eraseText = ""; eraseAsk = true }, Modifier.fillMaxWidth(), color = NovaColors.red)
        }

        // ---- about
        GlassCard(Modifier.fillMaxWidth()) {
            SectionHeader("NOVA ONE")
            val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
            Text(pick(lang, "Your World. Your Phone. One App.", "আপনার বিশ্ব। আপনার ফোন। একটি অ্যাপ।"), fontWeight = FontWeight.SemiBold)
            MutedText(pick(lang, "Version ", "সংস্করণ ") + ver)
            MutedText(pick(lang, "Data sources: Open-Meteo (weather), Dhaka Stock Exchange website (prices), Google News RSS (share news), official Bangladesh government holiday notices.", "তথ্যসূত্র: Open-Meteo (আবহাওয়া), ঢাকা স্টক এক্সচেঞ্জ ওয়েবসাইট (দাম), Google News RSS (শেয়ার সংবাদ), বাংলাদেশ সরকারের ছুটির প্রজ্ঞাপন।"))
            MutedText(pick(lang, "Limits: weather notices are derived from forecasts, not official warnings; Hijri dates are calculated and may differ by a day from moon sighting; DSE data is read from a public web page and may be delayed or unavailable.", "সীমাবদ্ধতা: আবহাওয়া নোটিশ পূর্বাভাস থেকে তৈরি, সরকারি সতর্কতা নয়; হিজরি তারিখ গণনা করা, চাঁদ দেখার সাথে একদিন ভিন্ন হতে পারে; ডিএসই তথ্য ওয়েব পেজ থেকে পড়া, দেরি বা অনুপস্থিত হতে পারে।"))
        }
    }

    if (place) {
        PlaceDialog(lang, { place = false }) { name, lat, lon, gps ->
            place = false
            app.save { put(Prefs.PLACE, name); put(Prefs.LAT, lat); put(Prefs.LON, lon); put(Prefs.USE_GPS, gps) }
            app.reschedule()
        }
    }

    val rf = restoreFile
    if (rf != null) {
        ConfirmDialog(
            pick(lang, "Restore backup?", "ব্যাকআপ রিস্টোর করবেন?"),
            pick(lang, "This REPLACES all current data and settings with the backup. The app will close afterwards — open it again.", "এটি বর্তমান সব তথ্য ও সেটিংস ব্যাকআপ দিয়ে বদলে দেবে। এরপর অ্যাপ বন্ধ হবে — আবার খুলুন।"),
            pick(lang, "Restore", "রিস্টোর"),
            onConfirm = {
                restoreFile = null
                scope.launch {
                    busy = true
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            ZipFile(rf).use { z ->
                                val dbEntry = z.getEntry("nova.db") ?: return@withContext false
                                NovaDb.closeAndReset()
                                val dbf = ctx.getDatabasePath(NovaDb.FILE)
                                File(dbf.path + "-wal").delete()
                                File(dbf.path + "-shm").delete()
                                z.getInputStream(dbEntry).use { i -> dbf.outputStream().use { o -> i.copyTo(o) } }
                                val se = z.getEntry("settings.json")
                                if (se != null) {
                                    val text = z.getInputStream(se).bufferedReader(Charsets.UTF_8).use { it.readText() }
                                    restorePrefsJson(ctx, text)
                                }
                            }
                            rf.delete()
                            true
                        } catch (e: Exception) {
                            false
                        }
                    }
                    busy = false
                    if (ok) {
                        ctx.toast(pick(lang, "Restored. Closing — please reopen NOVA ONE.", "রিস্টোর হয়েছে। বন্ধ হচ্ছে — NOVA ONE আবার খুলুন।"))
                        utilActivity(ctx)?.finishAffinity()
                    } else ctx.toast(pick(lang, "Restore failed.", "রিস্টোর ব্যর্থ হয়েছে।"))
                }
            },
            onDismiss = { restoreFile = null; rf.delete() }
        )
    }

    if (eraseAsk) {
        NovaDialog(
            title = pick(lang, "Erase all data?", "সব তথ্য মুছবেন?"),
            onDismiss = { eraseAsk = false },
            confirmText = pick(lang, "Erase", "মুছুন"),
            confirmEnabled = eraseText.trim().uppercase() == "DELETE",
            onConfirm = {
                eraseAsk = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        try {
                            NovaDb.closeAndReset()
                            ctx.deleteDatabase(NovaDb.FILE)
                            ctx.settingsStore.edit { it.clear() }
                            ctx.filesDir.listFiles()?.forEach { it.deleteRecursively() }
                            ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        } catch (e: Exception) {
                        }
                    }
                    utilActivity(ctx)?.finishAffinity()
                }
            }
        ) {
            Text(pick(lang, "This permanently deletes your portfolio, expenses, tasks, events, scans, voice notes and settings from this phone. It cannot be undone. Type DELETE to confirm.", "এতে এই ফোন থেকে আপনার পোর্টফোলিও, খরচ, করণীয়, ইভেন্ট, স্ক্যান, ভয়েস নোট ও সেটিংস স্থায়ীভাবে মুছে যাবে। ফেরানো যাবে না। নিশ্চিত করতে DELETE লিখুন।"))
            NovaField(eraseText, { eraseText = it }, "DELETE")
        }
    }
}
