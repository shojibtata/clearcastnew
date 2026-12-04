package com.novaone.app.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Bangladesh time zone — all date logic (holidays, weekday, Bangla date) uses it. */
val DHAKA: ZoneId = ZoneId.of("Asia/Dhaka")

fun todayBd(): LocalDate = LocalDate.now(DHAKA)

/** Pick the string for the active language ("bn" or "en"). */
fun pick(lang: String, en: String, bn: String): String = if (lang == "bn") bn else en

object Bn {
    private val D = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun digits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') D[c - '0'] else c)
        return sb.toString()
    }

    fun digits(i: Int): String = digits(i.toString())

    /** Monday..Sunday (java DayOfWeek.value 1..7) — ALWAYS Bengali, whatever the app language. */
    private val WEEKDAYS = arrayOf("সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার", "রবিবার")
    private val WEEKDAYS_SHORT = arrayOf("সোম", "মঙ্গল", "বুধ", "বৃহ", "শুক্র", "শনি", "রবি")

    fun weekday(d: LocalDate): String = WEEKDAYS[d.dayOfWeek.value - 1]
    fun weekdayShort(d: LocalDate): String = WEEKDAYS_SHORT[d.dayOfWeek.value - 1]

    val MONTHS_BN = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )
    val MONTHS_EN = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    val PRAYER_NAMES = arrayOf("ফজর", "সূর্যোদয়", "যোহর", "আসর", "মাগরিব", "এশা")
}

object Fmt {
    fun num(lang: String, s: String): String = if (lang == "bn") Bn.digits(s) else s
    fun num(lang: String, i: Int): String = num(lang, i.toString())

    fun month(lang: String, m: Int): String =
        if (lang == "bn") Bn.MONTHS_BN[m - 1] else Bn.MONTHS_EN[m - 1]

    /** 2 December 2026  /  ২ ডিসেম্বর ২০২৬ */
    fun date(d: LocalDate, lang: String): String =
        "${num(lang, d.dayOfMonth)} ${month(lang, d.monthValue)} ${num(lang, d.year)}"

    /** 2 December  /  ২ ডিসেম্বর */
    fun dayMonth(d: LocalDate, lang: String): String =
        "${num(lang, d.dayOfMonth)} ${month(lang, d.monthValue)}"

    /** Date followed by the Bengali weekday: "2 December 2026 · বুধবার". */
    fun dateWithWeekday(d: LocalDate, lang: String): String = "${date(d, lang)} · ${Bn.weekday(d)}"

    fun time(t: LocalTime, lang: String): String {
        val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
        val mm = t.minute.toString().padStart(2, '0')
        return if (lang == "bn") {
            val period = when (t.hour) {
                in 4..5 -> "ভোর"
                in 6..11 -> "সকাল"
                in 12..14 -> "দুপুর"
                in 15..17 -> "বিকাল"
                in 18..19 -> "সন্ধ্যা"
                else -> "রাত"
            }
            "$period ${Bn.digits("$h12:$mm")}"
        } else {
            "$h12:$mm ${if (t.hour < 12) "AM" else "PM"}"
        }
    }

    /** Bangladeshi digit grouping (12,34,567.50). */
    fun group(intPart: String): String {
        if (intPart.length <= 3) return intPart
        val last3 = intPart.takeLast(3)
        var rest = intPart.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }

    fun money(v: Double, sym: String, lang: String, decimals: Int = 2): String {
        val neg = v < 0
        val s = String.format(java.util.Locale.US, "%.${decimals}f", kotlin.math.abs(v))
        val ip = s.substringBefore('.')
        val fp = if (s.contains('.')) "." + s.substringAfter('.') else ""
        val out = sym + group(ip) + fp
        return (if (neg) "-" else "") + num(lang, out)
    }

    fun pct(v: Double, lang: String, signed: Boolean = true): String {
        val s = String.format(java.util.Locale.US, if (signed) "%+.2f%%" else "%.2f%%", v)
        return num(lang, s)
    }

    fun dec(v: Double, lang: String, d: Int = 1): String =
        num(lang, String.format(java.util.Locale.US, "%.${d}f", v))
}

data class BanglaDate(val day: Int, val monthIndex: Int, val year: Int) {
    val monthName: String get() = BanglaCalendar.MONTHS[monthIndex]
    val season: String get() = BanglaCalendar.SEASONS[monthIndex / 2]
    /** ১৮ অগ্রহায়ণ ১৪৩৩ বঙ্গাব্দ — always Bengali. */
    fun text(): String = "${Bn.digits(day)} $monthName ${Bn.digits(year)} বঙ্গাব্দ"
}

/**
 * Bangladesh revised Bangla calendar: 1 Boishakh = 14 April; Boishakh–Bhadro 31 days;
 * Ashwin–Choitro 30 days; Falgun gets 31 days when the Gregorian year it falls in is a leap year.
 */
object BanglaCalendar {
    val MONTHS = arrayOf(
        "বৈশাখ", "জ্যৈষ্ঠ", "আষাঢ়", "শ্রাবণ", "ভাদ্র", "আশ্বিন",
        "কার্তিক", "অগ্রহায়ণ", "পৌষ", "মাঘ", "ফাল্গুন", "চৈত্র"
    )
    val SEASONS = arrayOf("গ্রীষ্ম", "বর্ষা", "শরৎ", "হেমন্ত", "শীত", "বসন্ত")

    fun from(d: LocalDate): BanglaDate {
        val y = d.year
        val thisNewYear = LocalDate.of(y, 4, 14)
        val start: LocalDate
        val banglaYear: Int
        if (!d.isBefore(thisNewYear)) {
            start = thisNewYear; banglaYear = y - 593
        } else {
            start = LocalDate.of(y - 1, 4, 14); banglaYear = y - 594
        }
        var rem = ChronoUnit.DAYS.between(start, d).toInt()
        val falgunLeap = Year.isLeap((start.year + 1).toLong())
        val lens = intArrayOf(31, 31, 31, 31, 31, 30, 30, 30, 30, 30, if (falgunLeap) 31 else 30, 30)
        var m = 0
        while (m < 11 && rem >= lens[m]) { rem -= lens[m]; m++ }
        return BanglaDate(rem + 1, m, banglaYear)
    }
}

data class HijriDate(val day: Int, val month: Int, val year: Int) {
    val monthName: String get() = HijriCalendar.MONTHS[month - 1]
    fun text(): String = "${Bn.digits(day)} $monthName ${Bn.digits(year)} হিজরি"
}

/** Tabular (arithmetic) Islamic calendar with a user-adjustable day offset. Approximate — moon sighting decides. */
object HijriCalendar {
    val MONTHS = arrayOf(
        "মুহাররম", "সফর", "রবিউল আউয়াল", "রবিউস সানি", "জমাদিউল আউয়াল", "জমাদিউস সানি",
        "রজব", "শাবান", "রমজান", "শাওয়াল", "জিলকদ", "জিলহজ"
    )

    fun from(date: LocalDate, offsetDays: Int = 0): HijriDate {
        val jd = date.toEpochDay() + 2440588L + offsetDays
        var l = jd - 1948440L + 10632L
        val n = (l - 1) / 10631L
        l = l - 10631L * n + 354L
        val j = ((10985L - l) / 5316L) * ((50L * l) / 17719L) + (l / 5670L) * ((43L * l) / 15238L)
        l = l - ((30L - j) / 15L) * ((17719L * j) / 50L) - (j / 16L) * ((15238L * j) / 43L) + 29L
        val m = (24L * l) / 709L
        val d = l - (709L * m) / 24L
        val y = 30L * n + j - 30L
        return HijriDate(d.toInt(), m.toInt(), y.toInt())
    }

    /** First Gregorian day of Ramadan (month 9) for the Hijri year that contains or follows [from]. */
    fun nextRamadanStart(today: LocalDate, offsetDays: Int = 0): LocalDate {
        var d = today.minusDays(40)
        // scan forward up to ~460 days; Ramadan lasts ≤ 30 days so its end must not be before today
        for (i in 0..460) {
            val h = from(d, offsetDays)
            if (h.month == 9 && h.day == 1 && d.plusDays(29).isAfter(today.minusDays(1))) return d
            d = d.plusDays(1)
        }
        return today
    }
}
