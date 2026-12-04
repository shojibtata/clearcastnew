package com.novaone.app.data

import com.novaone.app.core.Bn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId

/** One birthday/anniversary-style day (from the app database or the phone). */
data class PersonDay(val name: String, val month: Int, val day: Int, val birthYear: Int?, val source: String, val kind: String = "BIRTHDAY")

data class Due(val category: String, val title: String, val body: String, val id: Int)

object Planner {
    fun safeDate(y: Int, m: Int, d: Int): LocalDate =
        if (m == 2 && d == 29 && !Year.isLeap(y.toLong())) LocalDate.of(y, 2, 28) else LocalDate.of(y, m, d)

    /** Next date (>= from) on which the event happens; null if a one-off event is already in the past. */
    fun occurrence(e: EventItem, from: LocalDate): LocalDate? {
        val base = LocalDate.ofEpochDay(e.epochDay)
        if (!e.yearly) return if (base.isBefore(from)) null else base
        var y = from.year
        repeat(2) {
            val c = safeDate(y, base.monthValue, base.dayOfMonth)
            if (!c.isBefore(from)) return c
            y++
        }
        return null
    }

    fun nextBirthday(p: PersonDay, from: LocalDate): LocalDate {
        var y = from.year
        repeat(2) {
            val c = safeDate(y, p.month, p.day)
            if (!c.isBefore(from)) return c
            y++
        }
        return safeDate(from.year + 1, p.month, p.day)
    }

    private fun triggerOf(date: LocalDate, timeMinutes: Int, remind: Int): LocalDateTime {
        val baseMin = if (timeMinutes >= 0) timeMinutes else 9 * 60
        return LocalDateTime.of(date, LocalTime.of(baseMin / 60, baseMin % 60)).minusMinutes(remind.toLong())
    }

    /** Reminder fire times (millis) for events and tasks, within [from-lookback, ∞). */
    fun reminderTimes(events: List<EventItem>, todos: List<TodoItem>, now: LocalDateTime, zone: ZoneId): List<Pair<Long, Any>> {
        val out = ArrayList<Pair<Long, Any>>()
        for (e in events) {
            if (e.remindMinutes < 0) continue
            var date = occurrence(e, now.toLocalDate().minusDays(1)) ?: continue
            var t = triggerOf(date, e.timeMinutes, e.remindMinutes)
            if (t.isBefore(now.minusMinutes(10)) && e.yearly) {
                date = occurrence(e, date.plusDays(1)) ?: continue
                t = triggerOf(date, e.timeMinutes, e.remindMinutes)
            }
            out.add(t.atZone(zone).toInstant().toEpochMilli() to e)
        }
        for (t in todos) {
            if (!t.remind || t.done || t.dueEpochDay < 0) continue
            val tt = triggerOf(LocalDate.ofEpochDay(t.dueEpochDay), t.dueMinutes, 0)
            out.add(tt.atZone(zone).toInstant().toEpochMilli() to t)
        }
        return out
    }

    fun eventTitle(e: EventItem, lang: String): String = when (e.kind) {
        "BIRTHDAY" -> (if (lang == "bn") "🎂 জন্মদিন: " else "🎂 Birthday: ") + e.title
        "ANNIVERSARY" -> (if (lang == "bn") "💍 বার্ষিকী: " else "💍 Anniversary: ") + e.title
        else -> e.title
    }

    fun weekdayLine(d: LocalDate, lang: String): String =
        com.novaone.app.core.Fmt.date(d, lang) + " · " + Bn.weekday(d)
}
