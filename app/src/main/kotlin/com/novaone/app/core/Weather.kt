package com.novaone.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Sky { CLEAR, PARTLY, CLOUDY, DRIZZLE, RAIN, HEAVY_RAIN, STORM, FOG, HAZE, SNOW }

data class WxHour(val time: LocalDateTime, val temp: Double, val prob: Int, val code: Int, val isDay: Boolean)

data class WxDay(
    val date: LocalDate, val code: Int, val max: Double, val min: Double, val prob: Int,
    val sunrise: LocalDateTime?, val sunset: LocalDateTime?, val rainSum: Double
)

data class Wx(
    val place: String, val lat: Double, val lon: Double, val fetchedAt: Long,
    val temp: Double, val feels: Double, val humidity: Int, val windKmh: Double, val windDir: Double,
    val code: Int, val isDay: Boolean, val cloud: Int, val precip: Double,
    val visibilityM: Double?, val rainProb: Int?, val localNow: LocalDateTime,
    val hourly: List<WxHour>, val daily: List<WxDay>
)

object WxMap {
    /** Map WMO weather code (+ visibility) to the animation/sky class. Never invents rain or lightning. */
    fun sky(code: Int, visibilityM: Double?): Sky {
        val base = when (code) {
            0, 1 -> Sky.CLEAR
            2 -> Sky.PARTLY
            3 -> Sky.CLOUDY
            45, 48 -> Sky.FOG
            51, 53, 55, 56, 57 -> Sky.DRIZZLE
            61, 63, 66, 67, 80, 81 -> Sky.RAIN
            65, 82 -> Sky.HEAVY_RAIN
            71, 73, 75, 77, 85, 86 -> Sky.SNOW
            95, 96, 99 -> Sky.STORM
            else -> Sky.CLOUDY
        }
        if ((base == Sky.CLEAR || base == Sky.PARTLY) && visibilityM != null && visibilityM < 5000.0) return Sky.HAZE
        return base
    }

    /** Rain intensity 0..1 for particle density. */
    fun intensity(code: Int): Float = when (code) {
        51, 56 -> 0.25f
        53 -> 0.35f
        55, 57 -> 0.45f
        61, 80 -> 0.5f
        63, 81, 66 -> 0.7f
        65, 67, 82 -> 1.0f
        95 -> 0.85f
        96, 99 -> 1.0f
        71, 77, 85 -> 0.4f
        73 -> 0.6f
        75, 86 -> 0.9f
        else -> 0.0f
    }

    fun label(code: Int, lang: String, hazy: Boolean = false): String {
        if (hazy) return pick(lang, "Hazy", "ধোঁয়াশা")
        return when (code) {
            0 -> pick(lang, "Clear sky", "পরিষ্কার আকাশ")
            1 -> pick(lang, "Mainly clear", "প্রায় পরিষ্কার")
            2 -> pick(lang, "Partly cloudy", "আংশিক মেঘলা")
            3 -> pick(lang, "Overcast", "মেঘলা আকাশ")
            45, 48 -> pick(lang, "Fog", "কুয়াশা")
            51, 53, 55 -> pick(lang, "Drizzle", "গুঁড়ি গুঁড়ি বৃষ্টি")
            56, 57 -> pick(lang, "Freezing drizzle", "হিমশীতল গুঁড়ি বৃষ্টি")
            61 -> pick(lang, "Light rain", "হালকা বৃষ্টি")
            63 -> pick(lang, "Moderate rain", "মাঝারি বৃষ্টি")
            65 -> pick(lang, "Heavy rain", "ভারী বৃষ্টি")
            66, 67 -> pick(lang, "Freezing rain", "হিমশীতল বৃষ্টি")
            71, 73, 75, 77 -> pick(lang, "Snow", "তুষারপাত")
            80 -> pick(lang, "Light rain showers", "হালকা ঝড়ো বৃষ্টি")
            81 -> pick(lang, "Rain showers", "ঝড়ো বৃষ্টি")
            82 -> pick(lang, "Violent rain showers", "প্রবল বৃষ্টি")
            85, 86 -> pick(lang, "Snow showers", "তুষার বৃষ্টি")
            95 -> pick(lang, "Thunderstorm", "বজ্রসহ বৃষ্টি")
            96, 99 -> pick(lang, "Thunderstorm with hail", "শিলাবৃষ্টিসহ বজ্রঝড়")
            else -> pick(lang, "Cloudy", "মেঘলা")
        }
    }

    fun compass(deg: Double, lang: String): String {
        val en = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val bn = arrayOf("উ", "উ-উপূ", "উপূ", "পূ-উপূ", "পূ", "পূ-দপূ", "দপূ", "দ-দপূ", "দ", "দ-দপ", "দপ", "প-দপ", "প", "প-উপ", "উপ", "উ-উপ")
        val i = (((deg % 360.0) + 360.0) % 360.0 / 22.5 + 0.5).toInt() % 16
        return if (lang == "bn") bn[i] else en[i]
    }

    /** Derived, forecast-based notices. Open-Meteo has no official alert feed — these are labelled as such. */
    fun advisories(w: Wx, lang: String): List<String> {
        val out = ArrayList<String>()
        val next = w.hourly.take(24)
        val storm = next.firstOrNull { it.code in intArrayOf(95, 96, 99) }
        if (storm != null) out.add(pick(lang, "Thunderstorm possible around ${Fmt.time(storm.time.toLocalTime(), lang)}.", "${Fmt.time(storm.time.toLocalTime(), lang)} নাগাদ বজ্রসহ বৃষ্টির সম্ভাবনা।"))
        val heavy = next.firstOrNull { it.code == 65 || it.code == 82 }
        if (heavy != null) out.add(pick(lang, "Heavy rain forecast around ${Fmt.time(heavy.time.toLocalTime(), lang)}.", "${Fmt.time(heavy.time.toLocalTime(), lang)} নাগাদ ভারী বৃষ্টির পূর্বাভাস।"))
        val hot = next.maxOfOrNull { it.temp } ?: w.temp
        if (hot >= 38.0) out.add(pick(lang, "High temperature up to ${Fmt.dec(hot, lang, 0)}°C expected — stay hydrated.", "তাপমাত্রা ${Fmt.dec(hot, lang, 0)}°সে পর্যন্ত উঠতে পারে — প্রচুর পানি পান করুন।"))
        if (w.windKmh >= 40.0) out.add(pick(lang, "Strong wind: ${Fmt.dec(w.windKmh, lang, 0)} km/h.", "প্রবল বাতাস: ${Fmt.dec(w.windKmh, lang, 0)} কিমি/ঘণ্টা।"))
        if (w.code == 45 || w.code == 48) out.add(pick(lang, "Fog — reduced visibility.", "কুয়াশা — দৃষ্টিসীমা কম।"))
        return out
    }

    /** 0 = full day/night, up to 1 = right at sunrise or sunset (within [windowMin] minutes). */
    fun twilight(now: LocalDateTime, today: WxDay?, windowMin: Int = 45): Float {
        if (today == null) return 0f
        var best = Long.MAX_VALUE
        for (t in listOf(today.sunrise, today.sunset)) {
            if (t == null) continue
            val d = kotlin.math.abs(java.time.Duration.between(now, t).toMinutes())
            if (d < best) best = d
        }
        if (best == Long.MAX_VALUE || best > windowMin) return 0f
        return 1f - best.toFloat() / windowMin
    }
}

/** DSE trading window (Sun–Thu, 10:00–14:30 Bangladesh time) — an estimate, labelled as such in the UI. */
object Market {
    fun isOpen(now: LocalDateTime, holidays: List<Holiday>): Boolean {
        val d = now.toLocalDate()
        val dow = d.dayOfWeek.value // 1=Mon .. 7=Sun
        if (dow == 5 || dow == 6) return false
        if (holidays.any { it.date == d && it.region == null }) return false
        val t = now.toLocalTime()
        return !t.isBefore(LocalTime.of(10, 0)) && t.isBefore(LocalTime.of(14, 30))
    }

    fun isTradingDay(d: LocalDate, holidays: List<Holiday>): Boolean {
        val dow = d.dayOfWeek.value
        return dow != 5 && dow != 6 && holidays.none { it.date == d && it.region == null }
    }
}
