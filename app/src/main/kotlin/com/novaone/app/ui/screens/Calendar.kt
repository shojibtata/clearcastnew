package com.novaone.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.novaone.app.app
import com.novaone.app.core.BanglaCalendar
import com.novaone.app.core.Bn
import com.novaone.app.core.Fmt
import com.novaone.app.core.Holiday
import com.novaone.app.core.HolidayLogic
import com.novaone.app.core.HijriCalendar
import com.novaone.app.core.pick
import com.novaone.app.core.todayBd
import com.novaone.app.data.EventItem
import com.novaone.app.data.PersonDay
import com.novaone.app.data.Planner
import com.novaone.app.data.Prefs
import com.novaone.app.device.DeviceBirthdays
import com.novaone.app.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

private val KINDS = listOf("BIRTHDAY", "ANNIVERSARY", "FAMILY", "PERSONAL", "APPOINTMENT", "OTHER")

private fun kindLabel(k: String, lang: String): String = when (k) {
    "BIRTHDAY" -> pick(lang, "Birthday", "জন্মদিন")
    "ANNIVERSARY" -> pick(lang, "Anniversary", "বার্ষিকী")
    "FAMILY" -> pick(lang, "Family", "পারিবারিক")
    "PERSONAL" -> pick(lang, "Personal", "ব্যক্তিগত")
    "APPOINTMENT" -> pick(lang, "Appointment", "অ্যাপয়েন্টমেন্ট")
    else -> pick(lang, "Other", "অন্যান্য")
}

private fun eventOn(e: EventItem, d: LocalDate): Boolean {
    if (!e.yearly) return e.epochDay == d.toEpochDay()
    val b = LocalDate.ofEpochDay(e.epochDay)
    return !d.isBefore(b) && Planner.safeDate(d.year, b.monthValue, b.dayOfMonth) == d
}

private fun personOn(p: PersonDay, d: LocalDate): Boolean = Planner.safeDate(d.year, p.month, p.day) == d

@Composable
fun CalendarScreen(nav: NavController) {
    val ctx = LocalContext.current
    val s = LocalSettings.current
    val lang = s.lang
    val app = ctx.app
    val scope = rememberCoroutineScope()
    val today = todayBd()

    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var holidays by remember { mutableStateOf<List<Holiday>>(emptyList()) }
    var people by remember { mutableStateOf<List<PersonDay>>(emptyList()) }
    val events by app.db.dao().events().collectAsStateWithLifecycle(initialValue = emptyList<EventItem>())
    var editing by remember { mutableStateOf<EventItem?>(null) }
    var deleting by remember { mutableStateOf<EventItem?>(null) }
    var pendingPerm by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        holidays = try { app.holidays.load().values.flatMap { it.holidays } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    LaunchedEffect(s.contactBirthdays, s.calendarBirthdays) {
        people = if (s.contactBirthdays || s.calendarBirthdays) withContext(Dispatchers.IO) {
            try { DeviceBirthdays.load(ctx, s) } catch (e: Exception) { emptyList() }
        } else emptyList()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val w = pendingPerm
        pendingPerm = ""
        if (ok) app.save { if (w == "c") put(Prefs.CONTACT_BDAY, true) else put(Prefs.CAL_BDAY, true) }
        else ctx.toast(pick(lang, "Permission denied.", "অনুমতি দেওয়া হয়নি।"))
    }

    val ws = s.weekStart.coerceIn(1, 7)
    val baseWeek = LocalDate.of(2026, 1, 5).with(TemporalAdjusters.nextOrSame(DayOfWeek.of(ws)))
    val first = month.atDay(1)
    val lead = ((first.dayOfWeek.value - ws) + 7) % 7
    val cells = lead + month.lengthOfMonth()
    val rows = (cells + 6) / 7

    ScrollScreen(
        title = pick(lang, "Calendar", "ক্যালেন্ডার"),
        onBack = { nav.popBackStack() },
        fab = { AddFab { editing = EventItem(title = "", kind = "PERSONAL", epochDay = selected.toEpochDay()) } }
    ) {
        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.red) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.Filled.ChevronRight, contentDescription = pick(lang, "Previous", "আগের"), modifier = Modifier.rotate(180f))
                }
                Text(
                    Fmt.month(lang, month.monthValue) + " " + Fmt.num(lang, month.year),
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.ChevronRight, contentDescription = pick(lang, "Next", "পরের")) }
            }
            Row(Modifier.fillMaxWidth()) {
                for (i in 0..6) Text(Bn.weekdayShort(baseWeek.plusDays(i.toLong())), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0..6) {
                        val idx = r * 7 + c - lead
                        if (idx < 0 || idx >= month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f).height(56.dp))
                        } else {
                            val d = month.atDay(idx + 1)
                            val isSel = d == selected
                            val isToday = d == today
                            val hol = HolidayLogic.on(holidays, d).isNotEmpty()
                            val ev = events.any { eventOn(it, d) }
                            val bd = people.any { personOn(it, d) }
                            Column(
                                Modifier.weight(1f).height(56.dp).padding(1.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) NovaColors.violet.copy(alpha = 0.35f) else Color.Transparent)
                                    .then(if (isToday) Modifier.border(1.5.dp, NovaColors.cyan, RoundedCornerShape(12.dp)) else Modifier)
                                    .clickable { selected = d },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                            ) {
                                Text(Fmt.num(lang, d.dayOfMonth), fontWeight = FontWeight.Bold, color = if (hol || d.dayOfWeek == DayOfWeek.FRIDAY) NovaColors.red else MaterialTheme.colorScheme.onSurface)
                                Text(Bn.digits(BanglaCalendar.from(d).day), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(6.dp)) {
                                    if (hol) Box(Modifier.size(5.dp).clip(CircleShape).background(NovaColors.red))
                                    if (ev) Box(Modifier.size(5.dp).clip(CircleShape).background(NovaColors.violet))
                                    if (bd) Box(Modifier.size(5.dp).clip(CircleShape).background(NovaColors.pink))
                                }
                            }
                        }
                    }
                }
            }
            MutedText(pick(lang, "Small number = Bangla date · red dot holiday · violet your event · pink birthday", "ছোট সংখ্যা = বাংলা তারিখ · লাল বিন্দু ছুটি · বেগুনি আপনার ইভেন্ট · গোলাপি জন্মদিন"))
        }

        GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.violet) {
            Text(Bn.weekday(selected), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NovaColors.violet)
            Text(Fmt.date(selected, lang))
            Text(BanglaCalendar.from(selected).text(), style = MaterialTheme.typography.bodyMedium)
            Text(HijriCalendar.from(selected, s.hijriOffset).text(), style = MaterialTheme.typography.bodyMedium, color = NovaColors.teal)
            val hs = HolidayLogic.on(holidays, selected)
            for (h in hs) Text("🏳 " + pick(lang, h.en, h.bn) + if (h.provisional) pick(lang, " (provisional)", " (সম্ভাব্য)") else "", color = NovaColors.red, fontWeight = FontWeight.SemiBold)
            for (p in people.filter { personOn(it, selected) }) Text("🎂 " + pick(lang, "Birthday: ", "জন্মদিন: ") + p.name, color = NovaColors.pink, fontWeight = FontWeight.SemiBold)
            val evs = events.filter { eventOn(it, selected) }
            for (e in evs) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Planner.eventTitle(e, lang), fontWeight = FontWeight.SemiBold)
                        MutedText(kindLabel(e.kind, lang) + (if (e.timeMinutes >= 0) " · " + Fmt.time(java.time.LocalTime.of(e.timeMinutes / 60, e.timeMinutes % 60), lang) else "") + (if (e.yearly) " · " + pick(lang, "every year", "প্রতি বছর") else ""))
                    }
                    IconButton(onClick = { editing = e }) { Icon(Icons.Filled.Edit, contentDescription = pick(lang, "Edit", "সম্পাদনা")) }
                    IconButton(onClick = { deleting = e }) { Icon(Icons.Filled.Delete, contentDescription = pick(lang, "Delete", "মুছুন")) }
                }
            }
            if (hs.isEmpty() && evs.isEmpty() && people.none { personOn(it, selected) }) MutedText(pick(lang, "Nothing on this day. Tap + to add an event.", "এই দিনে কিছু নেই। + চেপে ইভেন্ট যোগ করুন।"))
        }

        if (!s.contactBirthdays || !s.calendarBirthdays) {
            GlassCard(Modifier.fillMaxWidth(), accent = NovaColors.pink) {
                SectionHeader(pick(lang, "Show birthdays from this phone", "ফোন থেকে জন্মদিন দেখান"))
                MutedText(pick(lang, "Read-only; nothing leaves your phone.", "শুধু পড়া হয়; কিছুই ফোনের বাইরে যায় না।"))
                if (!s.contactBirthdays) NovaButton(pick(lang, "Import from Contacts", "কন্টাক্টস থেকে আনুন"), {
                    if (utilHas(ctx, Manifest.permission.READ_CONTACTS)) app.save { put(Prefs.CONTACT_BDAY, true) }
                    else { pendingPerm = "c"; permLauncher.launch(Manifest.permission.READ_CONTACTS) }
                }, Modifier.fillMaxWidth(), tonal = true)
                if (!s.calendarBirthdays) NovaButton(pick(lang, "Import from Calendar", "ক্যালেন্ডার থেকে আনুন"), {
                    if (utilHas(ctx, Manifest.permission.READ_CALENDAR)) app.save { put(Prefs.CAL_BDAY, true) }
                    else { pendingPerm = "k"; permLauncher.launch(Manifest.permission.READ_CALENDAR) }
                }, Modifier.fillMaxWidth(), tonal = true)
            }
        }
    }

    val ed = editing
    if (ed != null) {
        var title by remember(ed) { mutableStateOf(ed.title) }
        var kind by remember(ed) { mutableStateOf(ed.kind) }
        var day by remember(ed) { mutableLongStateOf(ed.epochDay) }
        var time by remember(ed) { mutableIntStateOf(ed.timeMinutes) }
        var yearly by remember(ed) { mutableStateOf(ed.yearly) }
        var remind by remember(ed) { mutableIntStateOf(ed.remindMinutes) }
        var note by remember(ed) { mutableStateOf(ed.note) }
        NovaDialog(
            title = if (ed.id == 0L) pick(lang, "New event", "নতুন ইভেন্ট") else pick(lang, "Edit event", "ইভেন্ট সম্পাদনা"),
            onDismiss = { editing = null },
            confirmText = pick(lang, "Save", "সংরক্ষণ"),
            confirmEnabled = title.isNotBlank(),
            onConfirm = {
                val item = ed.copy(title = title.trim(), kind = kind, epochDay = day, timeMinutes = time, yearly = yearly, remindMinutes = remind, note = note.trim())
                editing = null
                scope.launch {
                    app.db.dao().putEvent(item)
                    selected = LocalDate.ofEpochDay(day)
                    month = YearMonth.from(selected)
                    app.reschedule()
                }
            }
        ) {
            NovaField(title, { title = it }, pick(lang, "Title", "শিরোনাম"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in KINDS) Pill(kindLabel(k, lang), kind == k, { kind = k })
            }
            DatePickerButton(day, { day = it }, pick(lang, "Date", "তারিখ"), Modifier.fillMaxWidth())
            SwitchRow(pick(lang, "All day", "সারাদিন"), time < 0, { on -> time = if (on) -1 else 9 * 60 })
            if (time >= 0) TimePickerButton(time, { time = it }, pick(lang, "Time", "সময়"), Modifier.fillMaxWidth())
            SwitchRow(pick(lang, "Repeat every year", "প্রতি বছর পুনরাবৃত্তি"), yearly, { yearly = it })
            MutedText(pick(lang, "Reminder", "রিমাইন্ডার"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val opts = listOf(-1 to pick(lang, "None", "নেই"), 0 to pick(lang, "At time", "সময়মতো"), 60 to pick(lang, "1 hour before", "১ ঘণ্টা আগে"), 1440 to pick(lang, "1 day before", "১ দিন আগে"))
                for ((v, l) in opts) Pill(l, remind == v, { remind = v })
            }
            NovaField(note, { note = it }, pick(lang, "Note (optional)", "নোট (ঐচ্ছিক)"), singleLine = false)
        }
    }
    val del = deleting
    if (del != null) {
        ConfirmDialog(
            pick(lang, "Delete event?", "ইভেন্ট মুছবেন?"), del.title, pick(lang, "Delete", "মুছুন"),
            onConfirm = { deleting = null; scope.launch { app.db.dao().deleteEvent(del.id); app.reschedule() } },
            onDismiss = { deleting = null }
        )
    }
}
