package com.novaone.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.BanglaCalendar
import com.novaone.app.core.Bn
import com.novaone.app.core.CalcMethod
import com.novaone.app.core.Fmt
import com.novaone.app.core.HijriCalendar
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.Prefs
import com.novaone.app.notify.Scheduler
import com.novaone.app.ui.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun islamicClock(d: Duration, lang: String): String {
    val secs = d.seconds.coerceAtLeast(0L)
    return Fmt.num(lang, String.format(Locale.US, "%02d:%02d:%02d", secs / 3600, (secs % 3600) / 60, secs % 60))
}

@Composable
private fun IslamicStepper(label: String, value: Int, min: Int, max: Int, suffix: String, onChange: (Int) -> Unit) {
    val lang = LocalLang.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onClick = { if (value > min) onChange(value - 1) }, enabled = value > min) { Text("−") }
        Text(
            (if (value > 0) "+" else "") + Fmt.num(lang, value) + suffix,
            Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold
        )
        OutlinedButton(onClick = { if (value < max) onChange(value + 1) }, enabled = value < max) { Text("+") }
    }
}

@Composable
fun IslamicScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val tick by homeTick(1000L)
    val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(tick), ZoneId.systemDefault())
    val date = now.toLocalDate()
    val today = todayBd()
    val day = remember(s.lat, s.lon, s.prayerMethod, s.hanafi, s.adjust, date) { Scheduler.prayerDay(s, date) }
    val tomorrow = remember(s.lat, s.lon, s.prayerMethod, s.hanafi, s.adjust, date) { Scheduler.prayerDay(s, date.plusDays(1)) }
    val hijri = remember(today, s.hijriOffset) { HijriCalendar.from(today, s.hijriOffset) }
    val bangla = remember(today) { BanglaCalendar.from(today) }
    val ramadan = remember(date, s.hijriOffset) { Scheduler.isRamadan(s, date) }
    val haptic = LocalHapticFeedback.current
    var tasbih by rememberSaveable { mutableIntStateOf(0) }
    val compass by rememberCompassReading()
    val qibla = remember(s.lat, s.lon) { compassQibla(s.lat, s.lon).toFloat() }
    val decl = remember(s.lat, s.lon) { compassDeclination(s.lat, s.lon) }
    val trueHeading = ((compass.heading + decl) % 360f + 360f) % 360f

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            app.save {
                put(Prefs.AZAN_URI, uri?.toString() ?: "")
                put(Prefs.AZAN_ON, uri != null)
            }
            app.reschedule()
        }
    }

    // next prayer
    val order = intArrayOf(0, 2, 3, 4, 5)
    var nextIdx = -1
    for (i in order) if (day.at(i).isAfter(now)) { nextIdx = i; break }
    val target = if (nextIdx >= 0) day.at(nextIdx) else tomorrow.at(0)
    val nameIdx = if (nextIdx >= 0) nextIdx else 0

    ScrollScreen(title = pick(lang, "Islamic Companion", "ইসলামিক সঙ্গী"), onBack = { nav.popBackStack() }) {
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
            Text(Fmt.dateWithWeekday(today, lang), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(bangla.text(), style = MaterialTheme.typography.bodyMedium)
            Text(hijri.text(), style = MaterialTheme.typography.bodyMedium, color = NovaColors.teal)
            MutedText(pick(lang, "Hijri date is calculated; it can differ by a day from moon sighting (adjust below).", "হিজরি তারিখ গণনা করা; চাঁদ দেখার সাথে একদিন ভিন্ন হতে পারে (নিচে সমন্বয় করুন)।"))
            MutedText(pick(lang, "Times for ", "সময়: ") + s.placeName)
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.teal) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MutedText(pick(lang, "Next prayer", "পরবর্তী নামাজ"))
                    Text(Bn.PRAYER_NAMES[nameIdx], style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = NovaColors.teal)
                    Text(Fmt.time(target.toLocalTime(), lang) + if (nextIdx < 0) " " + pick(lang, "(tomorrow)", "(আগামীকাল)") else "")
                }
                Column(horizontalAlignment = Alignment.End) {
                    MutedText(pick(lang, "Time left", "বাকি সময়"))
                    Text(islamicClock(Duration.between(now, target), lang), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            val times = day.list()
            for (i in 0..5) {
                val isNext = i == nextIdx
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (isNext) NovaColors.teal.copy(alpha = 0.22f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(Bn.PRAYER_NAMES[i], Modifier.weight(1f), fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal)
                    Text(Fmt.time(times[i], lang), fontWeight = FontWeight.Bold)
                }
            }
            MutedText(pick(lang, "Calculated with ${CalcMethod.of(s.prayerMethod).en}, ${if (s.hanafi) "Hanafi" else "Standard"} Asr.", "গণনা: ${CalcMethod.of(s.prayerMethod).bn}, ${if (s.hanafi) "হানাফি" else "সাধারণ"} আসর।"))
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.gold) {
            SectionHeader("সেহেরি ও ইফতার")
            val sehri = Scheduler.sehriEnd(s, day)
            val iftar = Scheduler.iftar(s, day)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { MutedText("সেহেরির শেষ সময়"); Text(Fmt.time(sehri, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NovaColors.gold) }
                Column(Modifier.weight(1f)) { MutedText("ইফতার"); Text(Fmt.time(iftar, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NovaColors.orange) }
            }
            if (ramadan) {
                val sehriAt = LocalDateTime.of(date, sehri)
                val iftarAt = LocalDateTime.of(date, iftar)
                val (label, at) = when {
                    now.isBefore(sehriAt) -> "সেহেরির শেষ সময়" to sehriAt
                    now.isBefore(iftarAt) -> "ইফতার" to iftarAt
                    else -> "আগামীকালের সেহেরি" to LocalDateTime.of(date.plusDays(1), Scheduler.sehriEnd(s, tomorrow))
                }
                Text("রমজান · " + Fmt.num(lang, hijri.day) + pick(lang, " Ramadan (approx.)", " তারিখ (আনুমানিক)"), fontWeight = FontWeight.Bold)
                Text("$label — " + islamicClock(Duration.between(now, at), lang), style = MaterialTheme.typography.titleMedium)
            } else {
                val start = remember(date, s.hijriOffset) { HijriCalendar.nextRamadanStart(date, s.hijriOffset) }
                val left = Duration.between(date.atStartOfDay(), start.atStartOfDay()).toDays()
                Text(pick(lang, "Ramadan starts in about ", "রমজান শুরু হতে প্রায় ") + Fmt.num(lang, left.toString()) + pick(lang, " days", " দিন বাকি"), fontWeight = FontWeight.Bold)
                MutedText(Fmt.dateWithWeekday(start, lang) + " · " + pick(lang, "approximate — depends on moon sighting", "আনুমানিক — চাঁদ দেখার উপর নির্ভরশীল"))
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.gold) {
            SectionHeader("কিবলা")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (compass.hasSensor) CompassDial(trueHeading, qibla, Modifier.size(240.dp))
            }
            Text("কিবলা: " + Fmt.num(lang, "${compassQibla(s.lat, s.lon).roundToInt()}°") + pick(lang, " from true north", " প্রকৃত উত্তর থেকে"), fontWeight = FontWeight.Bold)
            if (compass.hasSensor && compass.ready) {
                var diff = abs(trueHeading - qibla)
                if (diff > 180f) diff = 360f - diff
                if (diff <= 5f) Text("✔ " + pick(lang, "Phone top points to Qibla", "ফোনের মাথা কিবলার দিকে"), color = NovaColors.up, fontWeight = FontWeight.Bold)
                else MutedText(pick(lang, "Turn until the gold dot is at the top. Hold the phone flat.", "সোনালি বিন্দু উপরে না আসা পর্যন্ত ঘুরুন। ফোন সমতলভাবে ধরুন।"))
            } else if (!compass.hasSensor) {
                MutedText(pick(lang, "No compass sensor on this phone — the bearing above still works with a physical compass.", "এই ফোনে কম্পাস সেন্সর নেই — উপরের কোণ দিয়ে সাধারণ কম্পাসে কিবলা বের করুন।"))
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
            SectionHeader(pick(lang, "Prayer settings", "নামাজের সেটিংস"))
            MutedText(pick(lang, "Calculation method", "গণনা পদ্ধতি"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in CalcMethod.values()) {
                    Pill(pick(lang, m.en, m.bn), s.prayerMethod == m.id, { app.save { put(Prefs.P_METHOD, m.id) }; app.reschedule() })
                }
            }
            Spacer(Modifier.height(4.dp))
            MutedText(pick(lang, "Asr calculation", "আসরের হিসাব"))
            Segmented(
                listOf(pick(lang, "Hanafi", "হানাফি"), pick(lang, "Standard (Shafi'i)", "সাধারণ (শাফেয়ি)")),
                if (s.hanafi) 0 else 1, { i -> app.save { put(Prefs.P_HANAFI, i == 0) }; app.reschedule() }
            )
            Spacer(Modifier.height(4.dp))
            MutedText(pick(lang, "Minute adjustment for each time", "প্রতিটি সময়ের মিনিট সমন্বয়"))
            for (i in 0..5) {
                IslamicStepper(Bn.PRAYER_NAMES[i], s.adjust[i], -30, 30, pick(lang, " min", " মি")) { v ->
                    val list = s.adjust.toMutableList()
                    list[i] = v
                    app.save { putInts(Prefs.P_ADJUST, list) }
                    app.reschedule()
                }
            }
            IslamicStepper("সেহেরি — ফজরের আগে", s.sehriBefore, 0, 30, pick(lang, " min", " মি")) { v -> app.save { put(Prefs.SEHRI_BEFORE, v) }; app.reschedule() }
            IslamicStepper("ইফতার — মাগরিবের পরে", s.iftarAfter, 0, 15, pick(lang, " min", " মি")) { v -> app.save { put(Prefs.IFTAR_AFTER, v) }; app.reschedule() }
            IslamicStepper("হিজরি তারিখ সমন্বয়", s.hijriOffset, -2, 2, pick(lang, " day", " দিন")) { v -> app.save { put(Prefs.HIJRI_OFFSET, v) }; app.reschedule() }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.blue) {
            SectionHeader(pick(lang, "Prayer notifications", "নামাজের নোটিফিকেশন"))
            for (i in intArrayOf(0, 1, 2, 3, 4, 5)) {
                SwitchRow(Bn.PRAYER_NAMES[i], i.toString() in s.prayerNotify, { on ->
                    val set = s.prayerNotify.toMutableSet()
                    if (on) set.add(i.toString()) else set.remove(i.toString())
                    app.save { putList(Prefs.P_NOTIFY, set) }
                    app.reschedule()
                })
            }
            SwitchRow(pick(lang, "Vibrate", "ভাইব্রেশন"), s.vibrate, { v -> app.save { put(Prefs.VIBRATE, v) } })
            SwitchRow(pick(lang, "Use a custom sound", "নিজের সাউন্ড ব্যবহার করুন"), s.azanOn && s.azanUri.isNotEmpty(), { on ->
                if (!on) { app.save { put(Prefs.AZAN_ON, false) }; app.reschedule() }
                else {
                    val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
                    soundPicker.launch(i)
                }
            }, sub = pick(lang, "Pick any sound on your phone. No Azan audio is bundled in the app.", "ফোনের যেকোনো সাউন্ড বাছুন। অ্যাপে আজানের অডিও দেওয়া নেই।"))
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink) {
            SectionHeader(pick(lang, "Tasbih counter", "তাসবিহ কাউন্টার"))
            Text(
                Fmt.num(lang, tasbih), Modifier.fillMaxWidth(), style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = NovaColors.pink
            )
            NovaButton(pick(lang, "Tap to count", "গুনতে চাপুন"), { tasbih++; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }, Modifier.fillMaxWidth().height(64.dp), color = NovaColors.pink)
            NovaButton(pick(lang, "Reset", "রিসেট"), { tasbih = 0 }, Modifier.fillMaxWidth(), tonal = true)
        }
    }
}
