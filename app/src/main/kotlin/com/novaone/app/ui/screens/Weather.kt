package com.novaone.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.Bn
import com.novaone.app.core.Fmt
import com.novaone.app.core.Sky
import com.novaone.app.core.Wx
import com.novaone.app.core.WxMap
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.LocationHelper
import com.novaone.app.data.Place
import com.novaone.app.data.Prefs
import com.novaone.app.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import com.novaone.app.core.DHAKA
import kotlin.math.roundToInt

private fun wxIcon(code: Int, day: Boolean): ImageVector = when (code) {
    0, 1 -> if (day) Icons.Filled.WbSunny else Icons.Filled.NightsStay
    2, 3, 45, 48 -> Icons.Filled.Cloud
    95, 96, 99 -> Icons.Filled.Bolt
    else -> Icons.Filled.WaterDrop
}

private fun wxColor(code: Int): Color = when (code) {
    0, 1 -> NovaColors.gold
    95, 96, 99 -> NovaColors.orange
    in 51..86 -> NovaColors.cyan
    else -> NovaColors.blue
}

@Composable
fun WeatherScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app

    var wx by remember { mutableStateOf<Wx?>(null) }
    var loading by remember { mutableStateOf(true) }
    var offline by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var pickPlace by remember { mutableStateOf(false) }
    var alpha by remember(s.widgetAlpha) { mutableFloatStateOf(s.widgetAlpha.toFloat()) }

    LaunchedEffect(s.lat, s.lon, s.placeName, refreshKey) {
        loading = true
        val c = app.weather.cached()
        if (c != null && c.place == s.placeName) wx = c
        try {
            wx = app.weather.fetch(s.lat, s.lon, s.placeName)
            offline = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offline = true
        }
        loading = false
    }
    LaunchedEffect(wx) {
        val w = wx
        if (w != null) app.backdrop.value = homeBackdrop(w)
    }

    ScrollScreen(
        title = pick(lang, "Weather", "আবহাওয়া"),
        onBack = null,
        actions = {
            IconButton(onClick = { refreshKey++ }) { Icon(Icons.Filled.Refresh, contentDescription = pick(lang, "Refresh", "রিফ্রেশ")) }
        }
    ) {
        val today = todayBd()
        GlassCard(Modifier.fillMaxWidth(), onClick = { pickPlace = true }, accent = NovaColors.cyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = NovaColors.cyan)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.placeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    MutedText(Fmt.date(today, lang) + " · " + Bn.weekday(today))
                }
                MutedText(pick(lang, "Change", "পরিবর্তন"))
            }
        }

        val w = wx
        if (w == null) {
            GlassCard(Modifier.fillMaxWidth()) {
                if (loading) Text(pick(lang, "Loading weather…", "আবহাওয়া লোড হচ্ছে…"))
                else EmptyNote(pick(lang, "Weather is not available offline yet. Connect to the internet and refresh.", "অফলাইনে আবহাওয়া নেই। ইন্টারনেট চালু করে রিফ্রেশ করুন।"))
            }
        } else {
            val sky = WxMap.sky(w.code, w.visibilityM)
            GlassCard(Modifier.fillMaxWidth(), accent = wxColor(w.code)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(wxIcon(w.code, w.isDay), contentDescription = null, tint = wxColor(w.code), modifier = Modifier.size(56.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        BigText(Fmt.num(lang, "${w.temp.roundToInt()}°C"), size = 40)
                        Text(WxMap.label(w.code, lang, sky == Sky.HAZE), style = MaterialTheme.typography.titleMedium)
                        MutedText(pick(lang, "Feels like ", "অনুভূত ") + Fmt.num(lang, "${w.feels.roundToInt()}°"))
                    }
                    val d0 = w.daily.firstOrNull()
                    if (d0 != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("↑ " + Fmt.num(lang, "${d0.max.roundToInt()}°"), color = NovaColors.orange, fontWeight = FontWeight.Bold)
                            Text("↓ " + Fmt.num(lang, "${d0.min.roundToInt()}°"), color = NovaColors.cyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                val upd = Instant.ofEpochMilli(w.fetchedAt).atZone(DHAKA)
                MutedText(
                    pick(lang, "Updated ", "হালনাগাদ ") + Fmt.dayMonth(upd.toLocalDate(), lang) + ", " + Fmt.time(upd.toLocalTime(), lang) +
                        if (offline) pick(lang, " · offline — showing saved data", " · অফলাইন — সংরক্ষিত তথ্য") else ""
                )
            }

            val adv = WxMap.advisories(w, lang)
            if (adv.isNotEmpty()) {
                GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.orange) {
                    SectionHeader(pick(lang, "Forecast notices", "পূর্বাভাস নোটিশ"))
                    for (a in adv) Text("• $a", style = MaterialTheme.typography.bodyMedium)
                    MutedText(pick(lang, "Derived from forecast data — not an official warning.", "পূর্বাভাসের তথ্য থেকে তৈরি — সরকারি সতর্কবার্তা নয়।"))
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                SectionHeader(pick(lang, "Next 24 hours", "পরবর্তী ২৪ ঘণ্টা"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (h in w.hourly.take(24)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Fmt.time(h.time.toLocalTime(), lang), style = MaterialTheme.typography.labelSmall)
                            Icon(wxIcon(h.code, h.isDay), contentDescription = null, tint = wxColor(h.code), modifier = Modifier.size(26.dp))
                            Text(Fmt.num(lang, "${h.temp.roundToInt()}°"), fontWeight = FontWeight.Bold)
                            MutedText(Fmt.num(lang, "${h.prob}%"))
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                SectionHeader(pick(lang, "7-day forecast", "৭ দিনের পূর্বাভাস"))
                for (d in w.daily.take(7)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1.2f)) {
                            Text(Bn.weekday(d.date), fontWeight = FontWeight.Bold)
                            MutedText(Fmt.dayMonth(d.date, lang))
                        }
                        Icon(wxIcon(d.code, true), contentDescription = null, tint = wxColor(d.code), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(WxMap.label(d.code, lang), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.6f))
                        Text(Fmt.num(lang, "${d.max.roundToInt()}°/${d.min.roundToInt()}°"), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        MutedText(Fmt.num(lang, "${d.prob}%"))
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                SectionHeader(pick(lang, "Details", "বিস্তারিত"))
                val d0 = w.daily.firstOrNull()
                val rows = listOf(
                    pick(lang, "Humidity", "আর্দ্রতা") to Fmt.num(lang, "${w.humidity}%"),
                    pick(lang, "Wind", "বাতাস") to Fmt.num(lang, "${w.windKmh.roundToInt()}") + pick(lang, " km/h ", " কিমি/ঘ ") + WxMap.compass(w.windDir, lang),
                    pick(lang, "Cloud cover", "মেঘের আচ্ছাদন") to Fmt.num(lang, "${w.cloud}%"),
                    pick(lang, "Precipitation", "বৃষ্টিপাত") to Fmt.dec(w.precip, lang, 1) + " mm",
                    pick(lang, "Rain chance", "বৃষ্টির সম্ভাবনা") to (w.rainProb?.let { Fmt.num(lang, "$it%") } ?: pick(lang, "n/a", "নেই")),
                    pick(lang, "Visibility", "দৃষ্টিসীমা") to (w.visibilityM?.let { Fmt.dec(it / 1000.0, lang, 1) + pick(lang, " km", " কিমি") } ?: pick(lang, "n/a", "নেই")),
                    pick(lang, "Sunrise", "সূর্যোদয়") to (d0?.sunrise?.let { Fmt.time(it.toLocalTime(), lang) } ?: "—"),
                    pick(lang, "Sunset", "সূর্যাস্ত") to (d0?.sunset?.let { Fmt.time(it.toLocalTime(), lang) } ?: "—")
                )
                for (r in rows) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(r.first, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(r.second, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
            SectionHeader(pick(lang, "Background animation", "ব্যাকগ্রাউন্ড অ্যানিমেশন"))
            val modes = listOf("full", "reduced", "off")
            Segmented(
                listOf(pick(lang, "Full", "পূর্ণ"), pick(lang, "Reduced", "কম"), pick(lang, "Off", "বন্ধ")),
                modes.indexOf(s.anim).coerceAtLeast(0),
                { i -> app.save { put(Prefs.ANIM, modes[i]) } }
            )
            MutedText(pick(lang, "Reduced or Off saves battery.", "কম বা বন্ধ রাখলে ব্যাটারি সাশ্রয় হয়।"))
            Spacer(Modifier.height(8.dp))
            SectionHeader(pick(lang, "Widget transparency", "উইজেটের স্বচ্ছতা") + " · " + Fmt.num(lang, "${alpha.roundToInt()}%"))
            Slider(
                value = alpha,
                onValueChange = { alpha = it },
                valueRange = 10f..100f,
                onValueChangeFinished = {
                    val v = alpha.roundToInt()
                    app.save { put(Prefs.WIDGET_ALPHA, v) }
                    app.reschedule()
                }
            )
            MutedText(pick(lang, "Long-press the home screen → Widgets → NOVA ONE to add the weather widget.", "হোম স্ক্রিনে চেপে ধরুন → উইজেট → NOVA ONE থেকে আবহাওয়া উইজেট যোগ করুন।"))
        }
    }

    if (pickPlace) {
        PlaceDialog(
            lang = lang,
            onDismiss = { pickPlace = false },
            onChosen = { name, lat, lon, gps ->
                pickPlace = false
                app.save {
                    put(Prefs.PLACE, name); put(Prefs.LAT, lat); put(Prefs.LON, lon); put(Prefs.USE_GPS, gps)
                }
                app.reschedule()
            }
        )
    }
}

/** City search + "use my location" dialog (shared with Settings). */
@Composable
internal fun PlaceDialog(lang: String, onDismiss: () -> Unit, onChosen: (String, Double, Double, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.app
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun useLocation() {
        scope.launch {
            busy = true
            val loc = try { LocationHelper.current(ctx) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            busy = false
            if (loc == null) {
                msg = pick(lang, "Could not get your location. Turn on GPS and try again.", "আপনার অবস্থান পাওয়া যায়নি। জিপিএস চালু করে আবার চেষ্টা করুন।")
            } else {
                onChosen(pick(lang, "My location", "আমার অবস্থান"), loc.latitude, loc.longitude, true)
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) useLocation()
        else msg = pick(lang, "Location permission denied. You can still search for a city.", "অবস্থানের অনুমতি দেওয়া হয়নি। তবুও শহর খুঁজে নিতে পারেন।")
    }

    NovaDialog(
        title = pick(lang, "Choose location", "অবস্থান বাছাই করুন"),
        onDismiss = onDismiss,
        confirmText = pick(lang, "Close", "বন্ধ"),
        onConfirm = onDismiss
    ) {
        NovaButton(
            pick(lang, "Use my location", "আমার অবস্থান ব্যবহার করুন"),
            onClick = {
                if (LocationHelper.hasPermission(ctx)) useLocation()
                else launcher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            },
            icon = Icons.Filled.MyLocation, modifier = Modifier.fillMaxWidth(), enabled = !busy
        )
        MutedText(pick(lang, "Used only on this phone to fetch weather and prayer times.", "শুধু এই ফোনেই আবহাওয়া ও নামাজের সময় বের করতে ব্যবহৃত হয়।"))
        val doSearch: () -> Unit = {
            scope.launch {
                busy = true
                try {
                    results = app.weather.search(q.trim(), lang)
                    msg = if (results.isEmpty()) pick(lang, "No city found.", "কোনো শহর পাওয়া যায়নি।") else null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    msg = pick(lang, "Search failed — check your internet connection.", "খোঁজা যায়নি — ইন্টারনেট সংযোগ দেখুন।")
                }
                busy = false
            }
        }
        NovaField(
            value = q, onChange = { q = it }, label = pick(lang, "Search city", "শহর খুঁজুন"),
            imeAction = ImeAction.Search, onDone = doSearch
        )
        NovaButton(pick(lang, "Search", "খুঁজুন"), onClick = doSearch, tonal = true, modifier = Modifier.fillMaxWidth(), enabled = q.trim().length >= 2 && !busy)
        if (msg != null) MutedText(msg ?: "")
        for (p in results) {
            Text(
                p.label,
                Modifier.fillMaxWidth().clickable { onChosen(p.name, p.lat, p.lon, false) }.padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
