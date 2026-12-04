package com.novaone.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class CalcMethod(
    val id: String,
    val en: String,
    val bn: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaAfterMaghribMin: Int = 0
) {
    KARACHI("karachi", "Univ. of Islamic Sciences, Karachi (common in South Asia)", "ইসলামিক সায়েন্সেস বিশ্ববিদ্যালয়, করাচি (দক্ষিণ এশিয়ায় প্রচলিত)", 18.0, 18.0),
    MWL("mwl", "Muslim World League", "মুসলিম ওয়ার্ল্ড লীগ", 18.0, 17.0),
    ISNA("isna", "ISNA (North America)", "ISNA (উত্তর আমেরিকা)", 15.0, 15.0),
    EGYPT("egypt", "Egyptian General Authority of Survey", "মিশরীয় জেনারেল অথরিটি", 19.5, 17.5),
    MAKKAH("makkah", "Umm al-Qura, Makkah", "উম্মুল কুরা, মক্কা", 18.5, 0.0, 90);

    companion object {
        fun of(id: String): CalcMethod = values().firstOrNull { it.id == id } ?: KARACHI
    }
}

/** Times for one day, in local clock time of the chosen location. */
data class PrayerDay(
    val date: LocalDate,
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime
) {
    /** Ordered (index 0..5) ফজর, সূর্যোদয়, যোহর, আসর, মাগরিব, এশা. */
    fun list(): List<LocalTime> = listOf(fajr, sunrise, dhuhr, asr, maghrib, isha)
    fun at(i: Int): LocalDateTime = LocalDateTime.of(date, list()[i])
}

object PrayerCalc {
    private fun dtr(d: Double) = d * PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / PI
    private fun dsin(d: Double) = sin(dtr(d))
    private fun dcos(d: Double) = cos(dtr(d))
    private fun dtan(d: Double) = tan(dtr(d))
    private fun darcsin(x: Double) = rtd(asin(x))
    private fun darccos(x: Double) = rtd(acos(x))
    private fun darctan2(y: Double, x: Double) = rtd(atan2(y, x))
    private fun darccot(x: Double) = rtd(atan(1.0 / x))
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private class Sun(val decl: Double, val eqt: Double)

    private fun sunPosition(jd: Double): Sun {
        val dd = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * dd)
        val q = fixAngle(280.459 + 0.98564736 * dd)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * dd
        val ra = fixHour(darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = darcsin(dsin(e) * dsin(l))
        return Sun(decl, eqt)
    }

    private fun midDay(jd: Double, t: Double): Double = fixHour(12.0 - sunPosition(jd + t).eqt)

    private fun sunAngleTime(jd: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + t).decl
        val noon = midDay(jd, t)
        val v = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        val tt = darccos(v.coerceIn(-1.0, 1.0)) / 15.0
        return noon + if (ccw) -tt else tt
    }

    private fun asrTime(jd: Double, lat: Double, factor: Double, t: Double): Double {
        val decl = sunPosition(jd + t).decl
        val angle = -darccot(factor + dtan(abs(lat - decl)))
        return sunAngleTime(jd, lat, angle, t, false)
    }

    private fun toTime(hours: Double): LocalTime {
        var minutes = floor(hours * 60.0 + 0.5).toInt()
        minutes = ((minutes % 1440) + 1440) % 1440
        return LocalTime.of(minutes / 60, minutes % 60)
    }

    /**
     * @param tzHours UTC offset of the location in hours (Dhaka = 6.0)
     * @param adjust minute offsets in order ফজর, সূর্যোদয়, যোহর, আসর, মাগরিব, এশা
     */
    fun compute(
        date: LocalDate, lat: Double, lng: Double, tzHours: Double,
        method: CalcMethod, hanafi: Boolean, adjust: IntArray = IntArray(6), elevation: Double = 0.0
    ): PrayerDay {
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lng / (15.0 * 24.0)
        val riseSet = 0.833 + 0.0347 * sqrt(elevation)
        // initial guesses (hours): fajr, sunrise, dhuhr, asr, sunset, isha
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        var res = DoubleArray(6)
        repeat(2) {
            val p = DoubleArray(6) { t[it] / 24.0 }
            val fajr = sunAngleTime(jd, lat, method.fajrAngle, p[0], true)
            val sunrise = sunAngleTime(jd, lat, riseSet, p[1], true)
            val dhuhr = midDay(jd, p[2])
            val asr = asrTime(jd, lat, if (hanafi) 2.0 else 1.0, p[3])
            val sunset = sunAngleTime(jd, lat, riseSet, p[4], false)
            val isha = if (method.ishaAfterMaghribMin > 0) sunset + method.ishaAfterMaghribMin / 60.0
            else sunAngleTime(jd, lat, method.ishaAngle, p[5], false)
            res = doubleArrayOf(fajr, sunrise, dhuhr, asr, sunset, isha)
            t = res
        }
        val shift = tzHours - lng / 15.0
        fun f(i: Int) = toTime(res[i] + shift + adjust[i] / 60.0)
        return PrayerDay(date, f(0), f(1), f(2), f(3), f(4), f(5))
    }

    /** Index (0..5) of the next prayer strictly after [now] today, or -1 if all have passed. */
    fun nextIndex(day: PrayerDay, now: LocalDateTime): Int {
        if (day.date != now.toLocalDate()) return -1
        val l = day.list()
        for (i in l.indices) if (LocalDateTime.of(day.date, l[i]).isAfter(now)) return i
        return -1
    }
}
