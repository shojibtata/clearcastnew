package com.novaone.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.novaone.app.app
import com.novaone.app.core.BanglaCalendar
import com.novaone.app.core.Bn
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.Holiday
import com.novaone.app.core.HolidayLogic
import com.novaone.app.core.HijriCalendar
import com.novaone.app.core.Invest
import com.novaone.app.core.Sky
import com.novaone.app.core.TradeRec
import com.novaone.app.core.Wx
import com.novaone.app.core.WxMap
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.EventItem
import com.novaone.app.data.MoneyTxn
import com.novaone.app.data.NotifItem
import com.novaone.app.data.PersonDay
import com.novaone.app.data.Planner
import com.novaone.app.data.QuoteSnapshot
import com.novaone.app.data.Settings
import com.novaone.app.data.Trade
import com.novaone.app.data.WatchItem
import com.novaone.app.device.DeviceBirthdays
import com.novaone.app.notify.Notifier
import com.novaone.app.notify.Scheduler
import com.novaone.app.ui.EmptyNote
import com.novaone.app.ui.Features
import com.novaone.app.ui.GlassCard
import com.novaone.app.ui.HomeCards
import com.novaone.app.ui.Meter
import com.novaone.app.ui.MutedText
import com.novaone.app.ui.NovaColors
import com.novaone.app.ui.nn
import com.novaone.app.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------------ shared helpers

/** Epoch-millis ticker that only runs while the screen is visible (STARTED). */
@Composable
internal fun homeTick(intervalMs: Long): State<Long> {
    val f = remember(intervalMs) {
        flow<Long> {
            while (true) {
                emit(System.currentTimeMillis())
                delay(intervalMs)
            }
        }
    }
    return f.collectAsStateWithLifecycle(initialValue = System.currentTimeMillis())
}

@Composable
internal fun HomeCardHead(id: String, lang: String, color: Color, icon: ImageVector, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            HomeCards.title(id, lang),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailing != null) MutedText(trailing)
    }
}

@Composable
private fun HomeTag(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.20f)).padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun HomeMini(label: String, value: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun daysLabel(days: Long, lang: String): String = when {
    days <= 0L -> pick(lang, "Today", "আজ")
    days == 1L -> pick(lang, "Tomorrow", "আগামীকাল")
    else -> pick(lang, "in $days days", "${Fmt.num(lang, days.toString())} দিন পরে")
}

private fun stampText(millis: Long, lang: String): String {
    val z = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val d = z.withZoneSameInstant(DHAKA).toLocalDate()
    val t = Fmt.time(z.toLocalTime(), lang)
    return if (d == todayBd()) t else "${Fmt.dayMonth(d, lang)} ${Bn.weekday(d)}, $t"
}

private fun countdown(d: Duration, lang: String): String {
    val secs = d.seconds.coerceAtLeast(0L)
    val txt = String.format(Locale.US, "%02d:%02d:%02d", secs / 3600, (secs % 3600) / 60, secs % 60)
    return Fmt.num(lang, txt)
}

private fun gbText(bytes: Long, lang: String): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    val txt = if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
    else String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
    return Fmt.num(lang, txt)
}

// ------------------------------------------------------------------ date

@Composable
internal fun HomeDateCard(today: LocalDate, s: Settings) {
    val lang = s.lang
    val bd = remember(today) { BanglaCalendar.from(today) }
    val hd = remember(today, s.hijriOffset) { HijriCalendar.from(today, s.hijriOffset) }
    GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(NovaColors.violet.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = NovaColors.violet, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            MutedText(HomeCards.title("date", lang))
        }
        Spacer(Modifier.height(6.dp))
        // English / Gregorian date first, Bengali weekday immediately below (mandatory rule)
        Text(
            Fmt.date(today, lang),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            Bn.weekday(today),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "${bd.text()} · ${bd.season} ঋতু",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(hd.text(), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(8.dp))
            MutedText(tr("approx.", "আনুমানিক"))
        }
    }
}

// ------------------------------------------------------------------ holidays

private fun typeLabel(type: String, lang: String): String = when (type) {
    "general" -> pick(lang, "General holiday", "সাধারণ ছুটি")
    "executive" -> pick(lang, "Executive order", "নির্বাহী আদেশে ছুটি")
    "optional" -> pick(lang, "Optional", "ঐচ্ছিক ছুটি")
    else -> type
}

private fun regionLabel(region: String, lang: String): String =
    if (region == "CHT") pick(lang, "Hill districts only", "শুধু পার্বত্য জেলা") else region

@Composable
private fun HomeHolidayRow(h: Holiday, first: Boolean, today: LocalDate, lang: String) {
    val days = Duration.between(today.atStartOfDay(), h.date.atStartOfDay()).toDays()
    val dateText = if (h.date.year != today.year) Fmt.date(h.date, lang) else Fmt.dayMonth(h.date, lang)
    val bg = if (first) NovaColors.red.copy(alpha = 0.16f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1.1f)) {
            Text(dateText, style = if (first) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(daysLabel(days, lang), style = MaterialTheme.typography.labelSmall, color = NovaColors.orange, fontWeight = FontWeight.Bold)
        }
        Text(
            Bn.weekday(h.date),
            Modifier.weight(0.95f),
            style = if (first) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary
        )
        Column(Modifier.weight(1.7f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(h.bn, style = if (first) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            if (lang == "en" && h.en.isNotBlank()) {
                MutedText(h.en)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HomeTag(typeLabel(h.type, lang), NovaColors.blue)
                if (h.provisional) HomeTag(pick(lang, "Provisional · moon sighting", "চাঁদ দেখা সাপেক্ষে"), NovaColors.orange)
                else HomeTag(pick(lang, "Official", "সরকারি"), NovaColors.green)
            }
            if (h.region != null) HomeTag(regionLabel(h.region, lang), NovaColors.violet)
        }
    }
}

@Composable
internal fun HomeHolidaysCard(all: List<Holiday>?, today: LocalDate, lang: String, onClick: () -> Unit) {
    val list = remember(all, today) {
        val src = all ?: emptyList()
        // auto-rotation: only dates >= today are listed, so passed holidays drop out by themselves
        val general = HolidayLogic.upcoming(src.filter { it.region == null }, today, 3)
        if (general.size >= 3) general else HolidayLogic.upcoming(src, today, 3)
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.red, padding = 14.dp) {
        HomeCardHead("holidays", lang, NovaColors.red, Icons.Filled.Event)
        if (all == null) {
            EmptyNote(tr("Loading holiday calendar…", "ছুটির তালিকা লোড হচ্ছে…"))
        } else if (list.isEmpty()) {
            EmptyNote(
                tr(
                    "No further holidays in the loaded official calendar. The list updates when the government publishes the next one.",
                    "লোড করা সরকারি তালিকায় আর কোনো ছুটি নেই। পরবর্তী তালিকা প্রকাশ হলে এটি হালনাগাদ হবে।"
                )
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text(tr("Date", "তারিখ"), Modifier.weight(1.1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Day", "বার"), Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Holiday", "ছুটির নাম"), Modifier.weight(1.7f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            list.forEachIndexed { i, h ->
                HomeHolidayRow(h, i == 0, today, lang)
            }
        }
    }
}

// ------------------------------------------------------------------ search & quick access

@Composable
internal fun HomeSearchCard(onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.blue, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = NovaColors.blue)
            Spacer(Modifier.width(12.dp))
            Text(
                tr("Search apps, tools, holidays, shares…", "অ্যাপ, টুল, ছুটি, শেয়ার খুঁজুন…"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HomeQuickCard(ids: List<String>, lang: String, onOpen: (String) -> Unit) {
    val feats = remember(ids) { ids.mapNotNull { Features.get(it) } }
    GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet, padding = 14.dp) {
        HomeCardHead("quick", lang, NovaColors.violet, Icons.Filled.Dashboard)
        if (feats.isEmpty()) {
            EmptyNote(tr("No shortcuts. Add some from Customize.", "কোনো শর্টকাট নেই। কাস্টমাইজ থেকে যোগ করুন।"))
        } else {
            val rows = feats.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (f in row) {
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(f.route) }.padding(vertical = 6.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(f.color.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(f.icon, contentDescription = null, tint = f.color, modifier = Modifier.size(26.dp))
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    f.title(lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        // keep tiles aligned when the last row is not full
                        for (k in row.size until 4) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ prayer & sehri/iftar

@Composable
internal fun HomePrayerCard(s: Settings, lang: String, onClick: () -> Unit) {
    val tick = homeTick(1000L)
    val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(tick.value), ZoneId.systemDefault())
    val date = now.toLocalDate()
    val day = remember(s.lat, s.lon, s.prayerMethod, s.hanafi, s.adjust, date) { Scheduler.prayerDay(s, date) }
    val tomorrow = remember(s.lat, s.lon, s.prayerMethod, s.hanafi, s.adjust, date) { Scheduler.prayerDay(s, date.plusDays(1)) }
    val order = intArrayOf(0, 2, 3, 4, 5) // সূর্যোদয় is shown but is not a prayer
    var nextIdx = -1
    for (i in order) {
        if (day.at(i).isAfter(now)) {
            nextIdx = i
            break
        }
    }
    val target = if (nextIdx >= 0) day.at(nextIdx) else tomorrow.at(0)
    val nameIdx = if (nextIdx >= 0) nextIdx else 0
    val remaining = Duration.between(now, target)
    val times = day.list()

    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.teal, padding = 14.dp) {
        HomeCardHead("prayer", lang, NovaColors.teal, Icons.Filled.NightsStay)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                MutedText(tr("Next prayer", "পরবর্তী নামাজ"))
                Text(Bn.PRAYER_NAMES[nameIdx], style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = NovaColors.teal)
                Text(
                    Fmt.time(target.toLocalTime(), lang) + if (nextIdx < 0) " " + tr("(tomorrow)", "(আগামীকাল)") else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                MutedText(tr("Time left", "বাকি সময়"))
                Text(countdown(remaining, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        for (r in 0..1) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0..2) {
                    val i = r * 3 + c
                    val isNext = i == nextIdx
                    val passed = !day.at(i).isAfter(now)
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isNext) NovaColors.teal.copy(alpha = 0.26f) else Color.Transparent)
                            .alpha(if (passed && !isNext) 0.6f else 1f)
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(Bn.PRAYER_NAMES[i], style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(Fmt.time(times[i], lang), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeSehriCard(s: Settings, lang: String, onClick: () -> Unit) {
    val tick = homeTick(1000L)
    val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(tick.value), ZoneId.systemDefault())
    val date = now.toLocalDate()
    val day = remember(s.lat, s.lon, s.prayerMethod, s.hanafi, s.adjust, date) { Scheduler.prayerDay(s, date) }
    val ramadan = remember(date, s.hijriOffset) { Scheduler.isRamadan(s, date) }
    val sehri = Scheduler.sehriEnd(s, day)
    val iftar = Scheduler.iftar(s, day)

    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.gold, padding = 14.dp) {
        HomeCardHead("sehri", lang, NovaColors.gold, Icons.Filled.Schedule)
        if (ramadan) {
            val hd = remember(date, s.hijriOffset) { HijriCalendar.from(date, s.hijriOffset) }
            val sehriAt = LocalDateTime.of(date, sehri)
            val iftarAt = LocalDateTime.of(date, iftar)
            var label: String? = null
            var at: LocalDateTime? = null
            if (now.isBefore(sehriAt)) {
                label = "সেহেরির শেষ সময়"
                at = sehriAt
            } else if (now.isBefore(iftarAt)) {
                label = "ইফতার"
                at = iftarAt
            } else if (Scheduler.isRamadan(s, date.plusDays(1))) {
                val tm = Scheduler.prayerDay(s, date.plusDays(1))
                label = "আগামীকালের সেহেরি"
                at = LocalDateTime.of(date.plusDays(1), Scheduler.sehriEnd(s, tm))
            }
            MutedText("রমজান · " + Fmt.num(lang, hd.day) + pick(lang, " Ramadan (approx.)", " তারিখ (আনুমানিক)"))
            if (label != null && at != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NovaColors.gold)
                        Text(Fmt.time(at.toLocalTime(), lang), style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        MutedText(tr("Time left", "বাকি সময়"))
                        Text(countdown(Duration.between(now, at), lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            val start = remember(date, s.hijriOffset) { HijriCalendar.nextRamadanStart(date, s.hijriOffset) }
            val daysLeft = Duration.between(date.atStartOfDay(), start.atStartOfDay()).toDays()
            Text(
                tr("Ramadan starts in about ", "রমজান শুরু হতে প্রায় ") + Fmt.num(lang, daysLeft.toString()) + tr(" days", " দিন বাকি"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NovaColors.gold
            )
            MutedText(
                Fmt.dateWithWeekday(start, lang) + " · " +
                    tr("approximate — depends on moon sighting", "আনুমানিক — চাঁদ দেখার উপর নির্ভরশীল")
            )
            Spacer(Modifier.height(6.dp))
            MutedText(tr("Today's times, for optional (nafl) fasting", "আজকের সময় — ঐচ্ছিক (নফল) রোজার জন্য"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HomeMini("সেহেরি", Fmt.time(sehri, lang), Modifier.weight(1f), NovaColors.gold)
            HomeMini("ইফতার", Fmt.time(iftar, lang), Modifier.weight(1f), NovaColors.orange)
        }
    }
}

// ------------------------------------------------------------------ weather

private fun skyIcon(sky: Sky, night: Boolean): ImageVector = when (sky) {
    Sky.CLEAR -> if (night) Icons.Filled.NightsStay else Icons.Filled.WbSunny
    Sky.PARTLY, Sky.CLOUDY, Sky.SNOW -> Icons.Filled.Cloud
    Sky.DRIZZLE, Sky.RAIN, Sky.HEAVY_RAIN -> Icons.Filled.WaterDrop
    Sky.STORM -> Icons.Filled.Bolt
    Sky.FOG, Sky.HAZE -> Icons.Filled.Air
}

@Composable
internal fun HomeWeatherCard(wx: Wx?, loading: Boolean, offline: Boolean, lang: String, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.cyan, padding = 14.dp) {
        HomeCardHead("weather", lang, NovaColors.cyan, Icons.Filled.WbSunny, wx?.place)
        if (wx == null) {
            EmptyNote(
                if (loading) tr("Loading weather…", "আবহাওয়া লোড হচ্ছে…")
                else tr("Weather isn't available (offline). Tap to open.", "আবহাওয়া পাওয়া যায়নি (অফলাইন)। খুলতে ট্যাপ করুন।")
            )
        } else {
            val sky = WxMap.sky(wx.code, wx.visibilityM)
            val d0 = wx.daily.firstOrNull()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(skyIcon(sky, !wx.isDay), contentDescription = null, tint = NovaColors.cyan, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        Fmt.num(lang, "${wx.temp.roundToInt()}°C"),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(WxMap.label(wx.code, lang, sky == Sky.HAZE), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                }
                if (d0 != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.num(lang, "↑${d0.max.roundToInt()}°"), style = MaterialTheme.typography.titleMedium, color = NovaColors.orange, fontWeight = FontWeight.Bold)
                        Text(Fmt.num(lang, "↓${d0.min.roundToInt()}°"), style = MaterialTheme.typography.titleMedium, color = NovaColors.cyan, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HomeMini(tr("Feels like", "অনুভূত"), Fmt.num(lang, "${wx.feels.roundToInt()}°"), Modifier.weight(1f))
                HomeMini(tr("Humidity", "আর্দ্রতা"), Fmt.num(lang, "${wx.humidity}%"), Modifier.weight(1f))
                HomeMini(
                    tr("Wind", "বাতাস"),
                    Fmt.num(lang, "${wx.windKmh.roundToInt()}") + " " + tr("km/h", "কিমি/ঘ") + " " + WxMap.compass(wx.windDir, lang),
                    Modifier.weight(1.4f)
                )
                HomeMini(tr("Rain", "বৃষ্টি"), if (wx.rainProb != null) Fmt.num(lang, "${wx.rainProb}%") else "—", Modifier.weight(0.9f))
            }
            val next = wx.daily.drop(1).take(3)
            if (next.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (d in next) {
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(NovaColors.cyan.copy(alpha = 0.14f)).padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(Bn.weekday(d.date), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(Fmt.num(lang, "${d.max.roundToInt()}° / ${d.min.roundToInt()}°"), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
            val adv = remember(wx, lang) { WxMap.advisories(wx, lang).firstOrNull() }
            if (adv != null) {
                Spacer(Modifier.height(8.dp))
                Text("⚠ $adv", style = MaterialTheme.typography.bodySmall, color = NovaColors.orange)
                MutedText(tr("Derived from the forecast — not an official warning.", "পূর্বাভাস থেকে প্রাপ্ত — সরকারি সতর্কবার্তা নয়।"))
            }
            Spacer(Modifier.height(6.dp))
            if (offline) {
                Text(
                    tr("Offline — showing data from ", "অফলাইন — দেখানো তথ্য ") + stampText(wx.fetchedAt, lang),
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaColors.orange
                )
            } else {
                MutedText(tr("Updated ", "হালনাগাদ ") + stampText(wx.fetchedAt, lang) + " · Open-Meteo")
            }
        }
    }
}

// ------------------------------------------------------------------ birthdays & events

private data class HomeUp(val title: String, val date: LocalDate, val sub: String?)

@Composable
internal fun HomeBirthdaysCard(today: LocalDate, s: Settings, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val lang = s.lang
    val dao = remember { ctx.app.db.dao() }
    val events by dao.events().collectAsStateWithLifecycle(initialValue = emptyList<EventItem>())
    var people by remember { mutableStateOf(emptyList<PersonDay>()) }
    LaunchedEffect(s.contactBirthdays, s.calendarBirthdays) {
        people = withContext(Dispatchers.IO) {
            try {
                DeviceBirthdays.load(ctx, s)
            } catch (e: Exception) {
                emptyList<PersonDay>()
            }
        }
    }
    val items = remember(events, people, today, lang) {
        val out = ArrayList<HomeUp>()
        val limit = today.plusDays(30)
        for (e in events) {
            val d = Planner.occurrence(e, today) ?: continue
            if (d.isAfter(limit)) continue
            out.add(HomeUp(Planner.eventTitle(e, lang), d, null))
        }
        for (p in people) {
            val d = Planner.nextBirthday(p, today)
            if (d.isAfter(limit)) continue
            val prefix = if (p.kind == "BIRTHDAY") pick(lang, "🎂 Birthday: ", "🎂 জন্মদিন: ") else "📅 "
            val sub = if (p.birthYear != null && p.kind == "BIRTHDAY") {
                val age = d.year - p.birthYear
                pick(lang, "turns $age", "${Fmt.num(lang, age.toString())} বছর পূর্ণ হবে")
            } else null
            out.add(HomeUp(prefix + p.name, d, sub))
        }
        out.sortedBy { it.date }.take(5)
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.pink, padding = 14.dp) {
        HomeCardHead("birthdays", lang, NovaColors.pink, Icons.Filled.Cake, tr("next 30 days", "পরবর্তী ৩০ দিন"))
        if (items.isEmpty()) {
            EmptyNote(tr("No birthdays or events in the next 30 days.", "পরবর্তী ৩০ দিনে কোনো জন্মদিন বা ইভেন্ট নেই।"))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (it in items) {
                    val days = Duration.between(today.atStartOfDay(), it.date.atStartOfDay()).toDays()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            MutedText(Fmt.dayMonth(it.date, lang) + " · " + Bn.weekday(it.date) + (if (it.sub != null) " · " + it.sub else ""))
                        }
                        HomeTag(daysLabel(days, lang), if (days <= 1L) NovaColors.pink else NovaColors.violet)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ watchlist & investment

@Composable
internal fun HomeWatchCard(quotes: QuoteSnapshot?, marketOpen: Boolean, lang: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { ctx.app.db.dao() }
    val watch by dao.watch().collectAsStateWithLifecycle(initialValue = emptyList<WatchItem>())
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.green, padding = 14.dp) {
        HomeCardHead(
            "watchlist", lang, NovaColors.green, Icons.Filled.ShowChart,
            if (marketOpen) tr("Market open (est.)", "বাজার খোলা (আনুমানিক)") else tr("Market closed (est.)", "বাজার বন্ধ (আনুমানিক)")
        )
        if (watch.isEmpty()) {
            EmptyNote(tr("Your watchlist is empty. Open Finance to add DSE shares.", "ওয়াচলিস্ট খালি। ডিএসই শেয়ার যোগ করতে ফাইন্যান্স খুলুন।"))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (w in watch.take(5)) {
                    val q = quotes?.quotes?.get(w.code)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.code, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            if (w.name.isNotBlank()) {
                                Text(w.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (q != null) {
                            val c = NovaColors.change(q.change)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Fmt.money(q.ltp, "", lang), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    Fmt.pct(q.changePct, lang),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            MutedText(tr("price n/a", "দাম নেই"))
                        }
                    }
                }
            }
            if (watch.size > 5) MutedText("+" + Fmt.num(lang, (watch.size - 5).toString()) + tr(" more", " টি আরও"))
        }
        Spacer(Modifier.height(6.dp))
        if (quotes != null) {
            MutedText(
                tr("Source: dsebd.org", "সূত্র: dsebd.org") + (if (quotes.stamp != null) " · ${quotes.stamp}" else "") +
                    " · " + tr("fetched ", "নামানো ") + stampText(quotes.fetchedAt, lang)
            )
        } else {
            MutedText(tr("No cached prices yet — open Finance to refresh.", "এখনো কোনো দাম সংরক্ষিত নেই — রিফ্রেশ করতে ফাইন্যান্স খুলুন।"))
        }
    }
}

private data class HomeInv(val holdings: Int, val value: Double, val cost: Double, val realized: Double, val missing: Int)

private fun computeInvest(trades: List<Trade>, q: QuoteSnapshot?): HomeInv {
    var value = 0.0
    var cost = 0.0
    var realized = 0.0
    var holdings = 0
    var missing = 0
    for ((code, list) in trades.groupBy { it.code }) {
        val h = Invest.position(code, list.map { TradeRec(it.side, it.qty, it.price, it.fees, it.commission, it.other, it.epochDay) })
        realized += h.realizedPL
        if (h.qty <= 0) continue
        holdings++
        val ltp = q?.quotes?.get(code)?.ltp
        if (ltp == null || ltp <= 0.0) {
            missing++
            continue
        }
        value += h.qty * ltp
        cost += h.totalCost
    }
    return HomeInv(holdings, value, cost, realized, missing)
}

@Composable
internal fun HomeInvestCard(quotes: QuoteSnapshot?, s: Settings, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val lang = s.lang
    val dao = remember { ctx.app.db.dao() }
    val trades by dao.trades().collectAsStateWithLifecycle(initialValue = emptyList<Trade>())
    val inv = remember(trades, quotes) { computeInvest(trades, quotes) }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.green, padding = 14.dp) {
        HomeCardHead("invest", lang, NovaColors.green, Icons.Filled.TrendingUp)
        if (inv.holdings == 0 && trades.isEmpty()) {
            EmptyNote(tr("No holdings yet. Add your trades in Finance.", "এখনো কোনো হোল্ডিং নেই। ফাইন্যান্সে আপনার ট্রেড যোগ করুন।"))
        } else {
            val pl = inv.value - inv.cost
            val pct = if (inv.cost > 0) pl / inv.cost * 100.0 else 0.0
            val c = NovaColors.change(pl)
            Text(
                Fmt.money(inv.value, s.currency, lang, 0),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold
            )
            MutedText(tr("Current value of ", "বর্তমান মূল্য — ") + Fmt.num(lang, inv.holdings.toString()) + tr(" holding(s) with prices", "টি দামসহ হোল্ডিং"))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeMini(tr("Invested (all-in)", "বিনিয়োগ (সব খরচসহ)"), Fmt.money(inv.cost, s.currency, lang, 0), Modifier.weight(1.2f))
                HomeMini(
                    tr("Unrealized", "অনিষ্পন্ন লাভ/ক্ষতি"),
                    Fmt.money(pl, s.currency, lang, 0) + if (inv.cost > 0) " (" + Fmt.pct(pct, lang) + ")" else "",
                    Modifier.weight(1.5f), c
                )
            }
            if (inv.realized != 0.0) {
                Spacer(Modifier.height(6.dp))
                HomeMini(tr("Realized (after charges)", "বাস্তবায়িত (খরচ বাদে)"), Fmt.money(inv.realized, s.currency, lang, 0), Modifier.fillMaxWidth(), NovaColors.change(inv.realized))
            }
            if (inv.missing > 0) {
                Spacer(Modifier.height(6.dp))
                MutedText(
                    Fmt.num(lang, inv.missing.toString()) +
                        tr(" holding(s) without a price are excluded.", "টি হোল্ডিং-এর দাম না থাকায় হিসাবে ধরা হয়নি।")
                )
            }
            MutedText(tr("Cost includes fees and commission.", "খরচে ফি ও কমিশন অন্তর্ভুক্ত।"))
        }
    }
}

// ------------------------------------------------------------------ battery

private data class HomeBat(val level: Int, val status: Int, val plugged: Int, val tempC: Double?)

private fun batFrom(i: Intent): HomeBat {
    val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    val pct = if (lvl >= 0 && scale > 0) (lvl * 100f / scale).roundToInt() else -1
    val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    return HomeBat(
        pct,
        i.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
        i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
        if (t == Int.MIN_VALUE) null else t / 10.0
    )
}

@Composable
internal fun HomeBatteryCard(lang: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var bat by remember { mutableStateOf<HomeBat?>(null) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                bat = batFrom(i)
            }
        }
        val sticky = ContextCompat.registerReceiver(ctx, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        if (sticky != null) bat = batFrom(sticky)
        onDispose {
            try {
                ctx.unregisterReceiver(r)
            } catch (e: Exception) {
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.lime, padding = 14.dp) {
        HomeCardHead("battery", lang, NovaColors.lime, Icons.Filled.BatteryFull)
        val b = bat
        if (b == null || b.level < 0) {
            EmptyNote(tr("Battery information isn't available.", "ব্যাটারির তথ্য পাওয়া যায়নি।"))
        } else {
            val color = if (b.level >= 50) NovaColors.green else if (b.level >= 20) NovaColors.orange else NovaColors.red
            val charging = b.status == BatteryManager.BATTERY_STATUS_CHARGING
            val full = b.status == BatteryManager.BATTERY_STATUS_FULL
            val statusText = when {
                full -> tr("Fully charged", "পূর্ণ চার্জ")
                charging -> tr("Charging", "চার্জ হচ্ছে")
                b.status == BatteryManager.BATTERY_STATUS_NOT_CHARGING -> tr("Not charging", "চার্জ হচ্ছে না")
                else -> tr("On battery", "ব্যাটারিতে চলছে")
            }
            val source = when (b.plugged) {
                BatteryManager.BATTERY_PLUGGED_AC -> tr("AC", "এসি")
                BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> tr("Wireless", "ওয়্যারলেস")
                else -> null
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.num(lang, "${b.level}%"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = color)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(statusText + if (source != null) " · $source" else "", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (b.tempC != null) {
                        MutedText(tr("Temperature ", "তাপমাত্রা ") + Fmt.num(lang, String.format(Locale.US, "%.1f°C", b.tempC)))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Meter(b.level / 100f, color)
        }
    }
}

// ------------------------------------------------------------------ storage

private data class HomeStorage(val total: Long, val free: Long)

@Composable
internal fun HomeStorageCard(lang: String, onClick: () -> Unit) {
    val st by produceState<HomeStorage?>(null) {
        value = withContext(Dispatchers.IO) {
            try {
                val sf = StatFs(Environment.getDataDirectory().path)
                HomeStorage(sf.totalBytes, sf.availableBytes)
            } catch (e: Exception) {
                null
            }
        }
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.violet, padding = 14.dp) {
        HomeCardHead("storage", lang, NovaColors.violet, Icons.Filled.Storage, tr("Internal", "অভ্যন্তরীণ"))
        val x = st
        if (x == null || x.total <= 0L) {
            EmptyNote(tr("Storage information isn't available.", "স্টোরেজের তথ্য পাওয়া যায়নি।"))
        } else {
            val used = x.total - x.free
            val frac = used.toFloat() / x.total.toFloat()
            val color = if (frac < 0.75f) NovaColors.violet else if (frac < 0.9f) NovaColors.orange else NovaColors.red
            Row(verticalAlignment = Alignment.Bottom) {
                Text(gbText(used, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = color)
                Spacer(Modifier.width(6.dp))
                MutedText(tr("used of ", "ব্যবহৃত, মোট ") + gbText(x.total, lang))
            }
            Spacer(Modifier.height(8.dp))
            Meter(frac, color)
            Spacer(Modifier.height(4.dp))
            MutedText(tr("Free: ", "খালি: ") + gbText(x.free, lang) + " · " + tr("tap for cleanup", "ক্লিনআপের জন্য ট্যাপ করুন"))
        }
    }
}

// ------------------------------------------------------------------ money

@Composable
internal fun HomeMoneyCard(today: LocalDate, s: Settings, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val lang = s.lang
    val dao = remember { ctx.app.db.dao() }
    val txns by dao.txns().collectAsStateWithLifecycle(initialValue = emptyList<MoneyTxn>())
    val sums = remember(txns, today) {
        val start = LocalDate.of(today.year, today.month, 1).toEpochDay()
        val end = start + today.lengthOfMonth() - 1
        var inc = 0.0
        var exp = 0.0
        var n = 0
        for (t in txns) {
            if (t.epochDay < start || t.epochDay > end) continue
            n++
            if (t.type == "INCOME") inc += t.amount else if (t.type == "EXPENSE") exp += t.amount
        }
        Triple(inc, exp, n)
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.orange, padding = 14.dp) {
        HomeCardHead("money", lang, NovaColors.orange, Icons.Filled.AccountBalanceWallet, Fmt.month(lang, today.monthValue))
        if (sums.third == 0) {
            EmptyNote(tr("No income or expenses recorded this month.", "এ মাসে কোনো আয় বা ব্যয় লেখা হয়নি।"))
        } else {
            val net = sums.first - sums.second
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeMini(tr("Income", "আয়"), Fmt.money(sums.first, s.currency, lang, 0), Modifier.weight(1f), NovaColors.up)
                HomeMini(tr("Expense", "ব্যয়"), Fmt.money(sums.second, s.currency, lang, 0), Modifier.weight(1f), NovaColors.down)
                HomeMini(tr("Net", "অবশিষ্ট"), Fmt.money(net, s.currency, lang, 0), Modifier.weight(1f), NovaColors.change(net))
            }
        }
    }
}

// ------------------------------------------------------------------ recent activity

@Composable
internal fun HomeActivityCard(lang: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { ctx.app.db.dao() }
    val notifs by dao.notifs().collectAsStateWithLifecycle(initialValue = emptyList<NotifItem>())
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, accent = NovaColors.blue, padding = 14.dp) {
        HomeCardHead("activity", lang, NovaColors.blue, Icons.Filled.Notifications)
        if (notifs.isEmpty()) {
            EmptyNote(tr("No recent activity yet.", "এখনো কোনো সাম্প্রতিক কার্যকলাপ নেই।"))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in notifs.take(5)) {
                    val z = Instant.ofEpochMilli(n.time).atZone(DHAKA)
                    val d = z.toLocalDate()
                    Column {
                        Text(n.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (n.body.isNotBlank()) {
                            Text(n.body, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        MutedText(
                            Notifier.catName(n.category, lang) + " · " + Fmt.dayMonth(d, lang) + " " + Bn.weekday(d) + ", " +
                                Fmt.time(z.toLocalTime(), lang)
                        )
                    }
                }
            }
        }
    }
}
