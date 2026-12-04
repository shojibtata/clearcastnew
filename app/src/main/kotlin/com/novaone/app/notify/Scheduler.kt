package com.novaone.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.novaone.app.NovaApp
import com.novaone.app.core.Bn
import com.novaone.app.core.CalcMethod
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Fmt
import com.novaone.app.core.HijriCalendar
import com.novaone.app.core.PrayerCalc
import com.novaone.app.core.PrayerDay
import com.novaone.app.core.pick
import com.novaone.app.data.Due
import com.novaone.app.data.EventItem
import com.novaone.app.data.Planner
import com.novaone.app.data.Settings
import com.novaone.app.data.TodoItem
import com.novaone.app.device.DeviceBirthdays
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Chain-style alarms: only the *next* prayer/reminder/digest is armed; each firing arms the next one. */
object Scheduler {
    const val ACT_PRAYER = "com.novaone.app.ALARM_PRAYER"
    const val ACT_REMIND = "com.novaone.app.ALARM_REMIND"
    const val ACT_DIGEST = "com.novaone.app.ALARM_DIGEST"
    const val ACT_MIDNIGHT = "com.novaone.app.ALARM_MIDNIGHT"
    const val ACT_TIMER = "com.novaone.app.ALARM_TIMER"

    private fun pi(ctx: Context, action: String, req: Int, extras: (Intent) -> Unit = {}): PendingIntent {
        val i = Intent(ctx, NovaReceiver::class.java).setAction(action)
        extras(i)
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun arm(ctx: Context, at: Long, p: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }

    private fun cancel(ctx: Context, action: String, req: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pi(ctx, action, req))
    }

    // ----------------------------------------------------------------- prayer & ramadan

    fun prayerDay(s: Settings, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): PrayerDay {
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
        return PrayerCalc.compute(date, s.lat, s.lon, offsetHours, CalcMethod.of(s.prayerMethod), s.hanafi, s.adjust.toIntArray())
    }

    fun isRamadan(s: Settings, date: LocalDate) = HijriCalendar.from(date, s.hijriOffset).month == 9

    /** Sehri end = ফজর minus the user's safety minutes; Iftar = মাগরিব plus the user's minutes. */
    fun sehriEnd(s: Settings, d: PrayerDay): LocalTime = d.fajr.minusMinutes(s.sehriBefore.toLong())
    fun iftar(s: Settings, d: PrayerDay): LocalTime = d.maghrib.plusMinutes(s.iftarAfter.toLong())

    private data class Slot(val at: LocalDateTime, val kind: String)

    private fun nextPrayerSlot(s: Settings, now: LocalDateTime): Slot? {
        val slots = ArrayList<Slot>()
        for (k in 0..2) {
            val date = now.toLocalDate().plusDays(k.toLong())
            val d = prayerDay(s, date)
            for (i in 0..5) if (i.toString() in s.prayerNotify) slots.add(Slot(d.at(i), "P$i"))
            if (isRamadan(s, date) && "ramadan" !in s.notifOff) {
                slots.add(Slot(LocalDateTime.of(date, sehriEnd(s, d).minusMinutes(20)), "SEHRI"))
                slots.add(Slot(LocalDateTime.of(date, iftar(s, d)), "IFTAR"))
            }
        }
        return slots.filter { it.at.isAfter(now.plusSeconds(3)) }.minByOrNull { it.at }
    }

    // ----------------------------------------------------------------- reminders

    suspend fun dueReminders(ctx: Context, from: Long, to: Long, lang: String): List<Due> {
        val dao = (ctx.applicationContext as NovaApp).db.dao()
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val out = ArrayList<Due>()
        for ((t, item) in Planner.reminderTimes(dao.eventsOnce(), dao.todosOnce(), now, zone)) {
            if (t in from..to) {
                if (item is EventItem) {
                    val date = Planner.occurrence(item, Instant.ofEpochMilli(t).atZone(zone).toLocalDate().minusDays(2)) ?: continue
                    out.add(Due(if (item.kind == "BIRTHDAY") "birthday" else "calendar", Planner.eventTitle(item, lang),
                        Planner.weekdayLine(date, lang), 4000 + item.id.toInt()))
                } else if (item is TodoItem) {
                    out.add(Due("reminder", item.title, pick(lang, "Task reminder", "টাস্ক রিমাইন্ডার") +
                        (if (item.dueEpochDay >= 0) " · " + Planner.weekdayLine(LocalDate.ofEpochDay(item.dueEpochDay), lang) else ""),
                        5000 + item.id.toInt()))
                }
            }
        }
        return out
    }

    private suspend fun nextReminderAt(ctx: Context): Long? {
        val dao = (ctx.applicationContext as NovaApp).db.dao()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        return Planner.reminderTimes(dao.eventsOnce(), dao.todosOnce(), LocalDateTime.now(zone), zone)
            .map { it.first }.filter { it > now + 2000 }.minOrNull()
    }

    // ----------------------------------------------------------------- public API

    suspend fun rescheduleAll(ctx: Context) {
        val app = ctx.applicationContext as NovaApp
        val s = app.prefs.snapshot()
        Notifier.ensureChannels(ctx, s)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)

        // prayer / ramadan chain
        val slot = nextPrayerSlot(s, now)
        if (slot != null) {
            arm(ctx, slot.at.atZone(zone).toInstant().toEpochMilli(), pi(ctx, ACT_PRAYER, 1) {
                it.putExtra("kind", slot.kind)
                it.putExtra("at", slot.at.atZone(zone).toInstant().toEpochMilli())
            })
        } else cancel(ctx, ACT_PRAYER, 1)

        // reminders chain
        val r = nextReminderAt(ctx)
        if (r != null) arm(ctx, r, pi(ctx, ACT_REMIND, 2) { it.putExtra("at", r) }) else cancel(ctx, ACT_REMIND, 2)

        // daily digest at 08:00 and a midnight refresh for widgets / recurring entries
        var digest = now.toLocalDate().atTime(8, 0)
        if (!digest.isAfter(now.plusSeconds(3))) digest = digest.plusDays(1)
        arm(ctx, digest.atZone(zone).toInstant().toEpochMilli(), pi(ctx, ACT_DIGEST, 3))
        val midnight = now.toLocalDate().plusDays(1).atTime(0, 0, 20)
        arm(ctx, midnight.atZone(zone).toInstant().toEpochMilli(), pi(ctx, ACT_MIDNIGHT, 4))
    }

    fun setTimer(ctx: Context, endMillis: Long) {
        arm(ctx, endMillis, pi(ctx, ACT_TIMER, 5))
    }

    fun cancelTimer(ctx: Context) = cancel(ctx, ACT_TIMER, 5)

    // ----------------------------------------------------------------- notification texts

    suspend fun postPrayer(ctx: Context, kind: String) {
        val app = ctx.applicationContext as NovaApp
        val s = app.prefs.snapshot()
        val lang = s.lang
        val today = LocalDate.now(DHAKA)
        val d = prayerDay(s, LocalDate.now())
        when {
            kind.startsWith("P") -> {
                val i = kind.substring(1).toIntOrNull() ?: return
                val name = Bn.PRAYER_NAMES[i]
                val time = Fmt.time(d.list()[i], lang)
                val title = if (i == 1) "$name — $time" else pick(lang, "Time for $name", "$name এর সময়")
                val body = pick(lang, "$name at $time · ", "নামাজের সময় · $name $time · ") + Planner.weekdayLine(today, lang)
                Notifier.post(ctx, s, "prayer", title, body, 100 + i, withStop = true)
            }
            kind == "SEHRI" -> Notifier.post(ctx, s, "ramadan", "সেহেরির শেষ সময় — ${Fmt.time(sehriEnd(s, d), lang)}",
                pick(lang, "Sehri ends in about 20 minutes.", "প্রায় ২০ মিনিট পর সেহেরির সময় শেষ হবে।") + " " + Planner.weekdayLine(today, lang), 120)
            kind == "IFTAR" -> Notifier.post(ctx, s, "ramadan", "ইফতারের সময় — ${Fmt.time(iftar(s, d), lang)}",
                pick(lang, "It is time for Iftar.", "ইফতারের সময় হয়েছে।") + " " + Planner.weekdayLine(today, lang), 121)
        }
    }

    suspend fun postDigest(ctx: Context) {
        val app = ctx.applicationContext as NovaApp
        val s = app.prefs.snapshot()
        val lang = s.lang
        val today = LocalDate.now(DHAKA)
        val dao = app.db.dao()

        // birthdays & anniversaries today (app database + phone)
        val names = ArrayList<String>()
        for (e in dao.eventsOnce()) {
            if ((e.kind == "BIRTHDAY" || e.kind == "ANNIVERSARY") && Planner.occurrence(e, today) == today) names.add(e.title)
        }
        for (p in DeviceBirthdays.load(ctx, s)) if (Planner.nextBirthday(p, today) == today) names.add(p.name)
        if (names.isNotEmpty()) {
            Notifier.post(ctx, s, "birthday", pick(lang, "🎂 Today: ", "🎂 আজ: ") + names.distinct().joinToString(", "),
                Planner.weekdayLine(today, lang), 200)
        }

        // government holiday today / tomorrow
        val years = app.holidays.load()
        val all = years.values.flatMap { it.holidays }
        val tomorrow = today.plusDays(1)
        val hTomorrow = all.filter { it.date == tomorrow && it.region == null }
        val hToday = all.filter { it.date == today && it.region == null }
        if (hToday.isNotEmpty()) {
            Notifier.post(ctx, s, "holiday", pick(lang, "Today is a government holiday", "আজ সরকারি ছুটি"),
                hToday.joinToString(", ") { pick(lang, it.en.ifEmpty { it.bn }, it.bn) } + " · " + Planner.weekdayLine(today, lang), 210)
        } else if (hTomorrow.isNotEmpty()) {
            Notifier.post(ctx, s, "holiday", pick(lang, "Tomorrow is a government holiday", "আগামীকাল সরকারি ছুটি"),
                hTomorrow.joinToString(", ") { pick(lang, it.en.ifEmpty { it.bn }, it.bn) } + " · " + Planner.weekdayLine(tomorrow, lang), 211)
        }

        // bills due in the next 3 days
        val ym = today.year * 100 + today.monthValue
        for (r in dao.recurringsOnce()) {
            if (!r.isBill || !r.active || r.lastAppliedYm == ym) continue
            val due = Planner.safeDate(today.year, today.monthValue, minOf(r.dayOfMonth, today.lengthOfMonth()))
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, due)
            if (days in 0..3) {
                Notifier.post(ctx, s, "bills", pick(lang, "Bill due: ${r.title}", "বিল পরিশোধের তারিখ: ${r.title}"),
                    Fmt.money(r.amount, s.currency, lang) + " · " + Planner.weekdayLine(due, lang), 300 + r.id.toInt())
            }
        }

        // tasks due today
        val dueTasks = dao.todosOnce().filter { !it.done && it.dueEpochDay == today.toEpochDay() }
        if (dueTasks.isNotEmpty()) {
            Notifier.post(ctx, s, "reminder", pick(lang, "${dueTasks.size} task(s) due today", "আজ ${Fmt.num(lang, dueTasks.size)}টি কাজের শেষ তারিখ"),
                dueTasks.joinToString(", ") { it.title }, 220)
        }
    }
}
