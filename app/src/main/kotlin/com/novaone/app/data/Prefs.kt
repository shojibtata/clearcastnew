package com.novaone.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.novaone.app.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object Defaults {
    val HOME = listOf(
        "date", "holidays", "search", "quick", "prayer", "sehri", "weather", "birthdays",
        "watchlist", "invest", "battery", "storage", "money", "activity"
    )
    val QUICK = listOf("islamic", "calendar", "todo", "finance", "money", "compass", "qr", "speed")
    val TOOLS = listOf(
        "search", "qr", "barcode", "qrgen", "docscan", "calc", "unit", "calendar", "files", "speed",
        "compass", "flash", "battery", "storage", "expense", "voice", "worldclock", "stopwatch", "timer"
    )
    val NAV = listOf("home", "finance", "weather", "tools", "settings")
    val FINANCE = listOf("summary", "watchlist", "holdings", "dividends", "news", "analysis", "month", "export")
    val CLOCKS = listOf("Asia/Dhaka", "Asia/Riyadh", "Asia/Dubai", "Europe/London", "America/New_York", "Asia/Tokyo")
    val ADJUST = listOf(0, 0, 2, 0, 0, 0) // minutes for ফজর, সূর্যোদয়, যোহর, আসর, মাগরিব, এশা
    val NOTIF_CATEGORIES = listOf(
        "weather", "prayer", "ramadan", "stock", "invest", "news", "calendar", "birthday",
        "holiday", "reminder", "bills", "storage", "battery"
    )
}

data class Settings(
    val lang: String = "bn",
    val theme: String = "system", // system | light | dark
    val onboarded: Boolean = false,
    val homeOrder: List<String> = Defaults.HOME,
    val homeHidden: Set<String> = emptySet(),
    val quick: List<String> = Defaults.QUICK,
    val toolsOrder: List<String> = Defaults.TOOLS,
    val toolsHidden: Set<String> = emptySet(),
    val navOrder: List<String> = Defaults.NAV,
    val financeOrder: List<String> = Defaults.FINANCE,
    val financeHidden: Set<String> = emptySet(),
    val anim: String = "full", // full | reduced | off
    val widgetAlpha: Int = 70,
    val useGps: Boolean = false,
    val placeName: String = "Dhaka",
    val lat: Double = 23.8103,
    val lon: Double = 90.4125,
    val prayerMethod: String = "karachi",
    val hanafi: Boolean = true,
    val adjust: List<Int> = Defaults.ADJUST,
    val sehriBefore: Int = 0,
    val iftarAfter: Int = 0,
    val hijriOffset: Int = 0,
    val prayerNotify: Set<String> = setOf("0", "2", "3", "4", "5"),
    val azanOn: Boolean = false,
    val azanUri: String = "",
    val vibrate: Boolean = true,
    val notifOff: Set<String> = emptySet(),
    val quietOn: Boolean = false,
    val quietStart: Int = 22 * 60,
    val quietEnd: Int = 6 * 60,
    val currency: String = "৳",
    val commissionPct: Double = 0.0,
    val newsOn: Boolean = true,
    val weekStart: Int = 6, // java DayOfWeek value: 6 = Saturday, 7 = Sunday, 1 = Monday
    val contactBirthdays: Boolean = false,
    val calendarBirthdays: Boolean = false,
    val holidayUrl: String = BuildConfig.HOLIDAY_URL_TEMPLATE,
    val biometric: Boolean = false,
    val clocks: List<String> = Defaults.CLOCKS
)

class Prefs(private val ctx: Context) {
    companion object {
        val LANG = stringPreferencesKey("lang")
        val THEME = stringPreferencesKey("theme")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val HOME_ORDER = stringPreferencesKey("home_order")
        val HOME_HIDDEN = stringPreferencesKey("home_hidden")
        val QUICK = stringPreferencesKey("quick")
        val TOOLS_ORDER = stringPreferencesKey("tools_order")
        val TOOLS_HIDDEN = stringPreferencesKey("tools_hidden")
        val NAV_ORDER = stringPreferencesKey("nav_order")
        val FIN_ORDER = stringPreferencesKey("fin_order")
        val FIN_HIDDEN = stringPreferencesKey("fin_hidden")
        val ANIM = stringPreferencesKey("anim")
        val WIDGET_ALPHA = intPreferencesKey("widget_alpha")
        val USE_GPS = booleanPreferencesKey("use_gps")
        val PLACE = stringPreferencesKey("place")
        val LAT = doublePreferencesKey("lat")
        val LON = doublePreferencesKey("lon")
        val P_METHOD = stringPreferencesKey("p_method")
        val P_HANAFI = booleanPreferencesKey("p_hanafi")
        val P_ADJUST = stringPreferencesKey("p_adjust")
        val SEHRI_BEFORE = intPreferencesKey("sehri_before")
        val IFTAR_AFTER = intPreferencesKey("iftar_after")
        val HIJRI_OFFSET = intPreferencesKey("hijri_offset")
        val P_NOTIFY = stringPreferencesKey("p_notify")
        val AZAN_ON = booleanPreferencesKey("azan_on")
        val AZAN_URI = stringPreferencesKey("azan_uri")
        val VIBRATE = booleanPreferencesKey("vibrate")
        val NOTIF_OFF = stringPreferencesKey("notif_off")
        val QUIET_ON = booleanPreferencesKey("quiet_on")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val CURRENCY = stringPreferencesKey("currency")
        val COMMISSION = doublePreferencesKey("commission_pct")
        val NEWS_ON = booleanPreferencesKey("news_on")
        val WEEK_START = intPreferencesKey("week_start")
        val CONTACT_BDAY = booleanPreferencesKey("contact_bday")
        val CAL_BDAY = booleanPreferencesKey("cal_bday")
        val HOLIDAY_URL = stringPreferencesKey("holiday_url")
        val BIOMETRIC = booleanPreferencesKey("biometric")
        val CLOCKS = stringPreferencesKey("clocks")
        val SELECTED_PORTFOLIO = intPreferencesKey("selected_portfolio")
        val LAST_MARKET_NOTE = stringPreferencesKey("last_market_note")
        val LAST_DIGEST = stringPreferencesKey("last_digest")
        val LAST_WX_NOTE = stringPreferencesKey("last_wx_note")
    }

    private fun csvList(s: String?, def: List<String>): List<String> =
        if (s == null) def else s.split(",").filter { it.isNotBlank() }

    private fun csvSet(s: String?): Set<String> = csvList(s, emptyList()).toSet()

    val flow: Flow<Settings> = ctx.settingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            val d = Settings()
            Settings(
                lang = p[LANG] ?: d.lang,
                theme = p[THEME] ?: d.theme,
                onboarded = p[ONBOARDED] ?: false,
                homeOrder = reconcile(csvList(p[HOME_ORDER], d.homeOrder), Defaults.HOME),
                homeHidden = csvSet(p[HOME_HIDDEN]),
                quick = csvList(p[QUICK], d.quick),
                toolsOrder = reconcile(csvList(p[TOOLS_ORDER], d.toolsOrder), Defaults.TOOLS),
                toolsHidden = csvSet(p[TOOLS_HIDDEN]),
                navOrder = reconcile(csvList(p[NAV_ORDER], d.navOrder), Defaults.NAV),
                financeOrder = reconcile(csvList(p[FIN_ORDER], d.financeOrder), Defaults.FINANCE),
                financeHidden = csvSet(p[FIN_HIDDEN]),
                anim = p[ANIM] ?: d.anim,
                widgetAlpha = p[WIDGET_ALPHA] ?: d.widgetAlpha,
                useGps = p[USE_GPS] ?: d.useGps,
                placeName = p[PLACE] ?: d.placeName,
                lat = p[LAT] ?: d.lat,
                lon = p[LON] ?: d.lon,
                prayerMethod = p[P_METHOD] ?: d.prayerMethod,
                hanafi = p[P_HANAFI] ?: d.hanafi,
                adjust = (p[P_ADJUST]?.split(",")?.mapNotNull { it.toIntOrNull() } ?: d.adjust)
                    .let { if (it.size == 6) it else d.adjust },
                sehriBefore = p[SEHRI_BEFORE] ?: d.sehriBefore,
                iftarAfter = p[IFTAR_AFTER] ?: d.iftarAfter,
                hijriOffset = p[HIJRI_OFFSET] ?: d.hijriOffset,
                prayerNotify = if (p[P_NOTIFY] == null) d.prayerNotify else csvSet(p[P_NOTIFY]),
                azanOn = p[AZAN_ON] ?: d.azanOn,
                azanUri = p[AZAN_URI] ?: d.azanUri,
                vibrate = p[VIBRATE] ?: d.vibrate,
                notifOff = csvSet(p[NOTIF_OFF]),
                quietOn = p[QUIET_ON] ?: d.quietOn,
                quietStart = p[QUIET_START] ?: d.quietStart,
                quietEnd = p[QUIET_END] ?: d.quietEnd,
                currency = p[CURRENCY] ?: d.currency,
                commissionPct = p[COMMISSION] ?: d.commissionPct,
                newsOn = p[NEWS_ON] ?: d.newsOn,
                weekStart = p[WEEK_START] ?: d.weekStart,
                contactBirthdays = p[CONTACT_BDAY] ?: false,
                calendarBirthdays = p[CAL_BDAY] ?: false,
                holidayUrl = p[HOLIDAY_URL] ?: d.holidayUrl,
                biometric = p[BIOMETRIC] ?: false,
                clocks = csvList(p[CLOCKS], d.clocks)
            )
        }

    /** Keep the saved order but drop unknown ids and append any new default ids (after app updates). */
    private fun reconcile(saved: List<String>, defaults: List<String>): List<String> {
        val known = saved.filter { it in defaults }.distinct()
        return known + defaults.filter { it !in known }
    }

    suspend fun snapshot(): Settings = flow.first()

    suspend fun <T> put(key: Preferences.Key<T>, v: T) {
        ctx.settingsStore.edit { it[key] = v }
    }

    suspend fun putList(key: Preferences.Key<String>, v: Collection<String>) {
        ctx.settingsStore.edit { it[key] = v.joinToString(",") }
    }

    suspend fun putInts(key: Preferences.Key<String>, v: List<Int>) {
        ctx.settingsStore.edit { it[key] = v.joinToString(",") }
    }

    suspend fun remove(vararg keys: Preferences.Key<*>) {
        ctx.settingsStore.edit { p -> keys.forEach { p.remove(it) } }
    }

    suspend fun intOrNull(key: Preferences.Key<Int>): Int? = ctx.settingsStore.data.first()[key]
    suspend fun stringOrNull(key: Preferences.Key<String>): String? = ctx.settingsStore.data.first()[key]
}
