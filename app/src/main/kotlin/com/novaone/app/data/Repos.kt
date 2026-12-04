package com.novaone.app.data

import android.content.Context
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.novaone.app.core.DHAKA
import com.novaone.app.core.Holiday
import com.novaone.app.core.Parsers
import com.novaone.app.core.Quote
import com.novaone.app.core.RssItem
import com.novaone.app.core.Wx
import com.novaone.app.core.WxDay
import com.novaone.app.core.WxHour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.coroutines.resume

object Net {
    /** HTTPS GET returning the body as text. Plain HTTP is refused. */
    fun get(url: String, timeoutMs: Int = 20000): String {
        require(url.startsWith("https://")) { "HTTPS required" }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15; SM-A576) NOVA-ONE/1.0")
            c.setRequestProperty("Accept", "*/*")
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

// ------------------------------------------------------------------ location

object LocationHelper {
    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Current location from Google Play services, or null when unavailable / not permitted. */
    suspend fun current(ctx: Context): Location? {
        if (!hasPermission(ctx)) return null
        return suspendCancellableCoroutine { cont ->
            try {
                val client = LocationServices.getFusedLocationProviderClient(ctx)
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            if (cont.isActive) cont.resume(loc)
                        } else {
                            client.lastLocation
                                .addOnSuccessListener { l2 -> if (cont.isActive) cont.resume(l2) }
                                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                        }
                    }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } catch (e: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }
}

// ------------------------------------------------------------------ weather (Open-Meteo)

data class Place(val name: String, val admin: String, val country: String, val lat: Double, val lon: Double) {
    val label: String get() = listOf(name, admin, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

class WeatherRepo(private val ctx: Context) {
    private val cacheFile get() = File(ctx.filesDir, "weather_cache.json")

    private fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,wind_speed_10m,wind_direction_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day,visibility" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,precipitation_sum" +
            "&timezone=auto&forecast_days=7&wind_speed_unit=kmh"

    /** Fetch live data; on success it is cached for offline use. Throws on network/parse failure. */
    suspend fun fetch(lat: Double, lon: Double, place: String): Wx = withContext(Dispatchers.IO) {
        val body = Net.get(url(lat, lon))
        val now = System.currentTimeMillis()
        val wx = parse(body, place, lat, lon, now)
        try {
            val wrap = JSONObject().put("place", place).put("lat", lat).put("lon", lon).put("fetchedAt", now).put("body", body)
            cacheFile.writeText(wrap.toString())
        } catch (e: Exception) {
        }
        wx
    }

    /** Last successfully fetched weather (shown with its age when offline). */
    suspend fun cached(): Wx? = withContext(Dispatchers.IO) {
        try {
            if (!cacheFile.exists()) return@withContext null
            val w = JSONObject(cacheFile.readText())
            parse(w.getString("body"), w.getString("place"), w.getDouble("lat"), w.getDouble("lon"), w.getLong("fetchedAt"))
        } catch (e: Exception) {
            null
        }
    }

    fun parse(json: String, place: String, lat: Double, lon: Double, fetchedAt: Long): Wx {
        val o = JSONObject(json)
        val cur = o.getJSONObject("current")
        val curTime = LocalDateTime.parse(cur.getString("time"))
        val h = o.getJSONObject("hourly")
        val ht = h.getJSONArray("time")
        val hTemp = h.getJSONArray("temperature_2m")
        val hProb = h.optJSONArray("precipitation_probability")
        val hCode = h.getJSONArray("weather_code")
        val hDay = h.optJSONArray("is_day")
        val hVis = h.optJSONArray("visibility")
        val startHour = curTime.truncatedTo(ChronoUnit.HOURS)
        var idx = 0
        for (i in 0 until ht.length()) {
            if (!LocalDateTime.parse(ht.getString(i)).isBefore(startHour)) { idx = i; break }
        }
        val hours = ArrayList<WxHour>()
        var i = idx
        while (i < ht.length() && hours.size < 25) {
            hours.add(
                WxHour(
                    LocalDateTime.parse(ht.getString(i)), hTemp.optDouble(i, 0.0),
                    hProb?.optInt(i, 0) ?: 0, hCode.optInt(i, 0), (hDay?.optInt(i, 1) ?: 1) == 1
                )
            )
            i++
        }
        val dd = o.getJSONObject("daily")
        val dt = dd.getJSONArray("time")
        val days = ArrayList<WxDay>()
        for (k in 0 until dt.length()) {
            days.add(
                WxDay(
                    LocalDate.parse(dt.getString(k)),
                    dd.getJSONArray("weather_code").optInt(k, 0),
                    dd.getJSONArray("temperature_2m_max").optDouble(k, 0.0),
                    dd.getJSONArray("temperature_2m_min").optDouble(k, 0.0),
                    dd.optJSONArray("precipitation_probability_max")?.optInt(k, 0) ?: 0,
                    dd.optJSONArray("sunrise")?.optString(k)?.takeIf { it.isNotEmpty() }?.let { LocalDateTime.parse(it) },
                    dd.optJSONArray("sunset")?.optString(k)?.takeIf { it.isNotEmpty() }?.let { LocalDateTime.parse(it) },
                    dd.optJSONArray("precipitation_sum")?.optDouble(k, 0.0) ?: 0.0
                )
            )
        }
        val vis = hVis?.optDouble(idx, Double.NaN)?.takeIf { !it.isNaN() }
        return Wx(
            place = place, lat = lat, lon = lon, fetchedAt = fetchedAt,
            temp = cur.getDouble("temperature_2m"),
            feels = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            humidity = cur.optInt("relative_humidity_2m", 0),
            windKmh = cur.optDouble("wind_speed_10m", 0.0),
            windDir = cur.optDouble("wind_direction_10m", 0.0),
            code = cur.optInt("weather_code", 0),
            isDay = cur.optInt("is_day", 1) == 1,
            cloud = cur.optInt("cloud_cover", 0),
            precip = cur.optDouble("precipitation", 0.0),
            visibilityM = vis,
            rainProb = hours.firstOrNull()?.prob,
            localNow = curTime,
            hourly = hours,
            daily = days
        )
    }

    suspend fun search(q: String, lang: String): List<Place> = withContext(Dispatchers.IO) {
        val body = Net.get("https://geocoding-api.open-meteo.com/v1/search?name=${Net.enc(q)}&count=8&language=${if (lang == "bn") "bn" else "en"}&format=json")
        val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
        (0 until arr.length()).map {
            val r = arr.getJSONObject(it)
            Place(r.optString("name"), r.optString("admin1"), r.optString("country"), r.getDouble("latitude"), r.getDouble("longitude"))
        }
    }
}

// ------------------------------------------------------------------ holidays

data class HolidayYear(val year: Int, val updated: String, val authority: String, val note: String, val holidays: List<Holiday>)

class HolidayRepo(private val ctx: Context) {
    private val dir get() = File(ctx.filesDir, "holidays").also { it.mkdirs() }

    private fun parse(text: String): HolidayYear? = try {
        val o = JSONObject(text)
        val arr = o.getJSONArray("holidays")
        val list = (0 until arr.length()).map {
            val h = arr.getJSONObject(it)
            Holiday(
                LocalDate.parse(h.getString("date")), h.getString("bn"), h.optString("en", ""),
                h.optString("type", "general"), h.optBoolean("religious", false), h.optBoolean("provisional", false),
                if (h.has("region")) h.getString("region") else null
            )
        }
        HolidayYear(o.getInt("year"), o.optString("updated", ""), o.optString("authority", ""), o.optString("note", ""), list)
    } catch (e: Exception) {
        null
    }

    /** Bundled official lists + any newer remote copies cached locally (the newer `updated` wins per year). */
    suspend fun load(): Map<Int, HolidayYear> = withContext(Dispatchers.IO) {
        val byYear = HashMap<Int, HolidayYear>()
        try {
            for (name in ctx.assets.list("holidays").orEmpty()) {
                val t = ctx.assets.open("holidays/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(t)?.let { byYear[it.year] = it }
            }
        } catch (e: Exception) {
        }
        for (f in dir.listFiles().orEmpty()) {
            val y = parse(f.readText()) ?: continue
            val cur = byYear[y.year]
            if (cur == null || y.updated >= cur.updated) byYear[y.year] = y
        }
        byYear
    }

    /**
     * Fetches official updates from the configured feed (URL template containing {year}); returns how many years changed.
     * A missing file (HTTP 404) simply means nothing new has been published.
     */
    suspend fun refreshRemote(template: String, years: List<Int>): Int = withContext(Dispatchers.IO) {
        if (!template.startsWith("https://") || !template.contains("{year}")) return@withContext 0
        val current = load()
        var changed = 0
        for (y in years) {
            try {
                val text = Net.get(template.replace("{year}", y.toString()), 15000)
                val parsed = parse(text) ?: continue
                if (parsed.year != y || parsed.holidays.isEmpty()) continue
                val have = current[y]
                if (have == null || parsed.updated > have.updated || parsed.holidays != have.holidays) {
                    File(dir, "$y.json").writeText(text)
                    changed++
                }
            } catch (e: Exception) {
            }
        }
        changed
    }
}

// ------------------------------------------------------------------ DSE prices + news

data class QuoteSnapshot(val quotes: Map<String, Quote>, val stamp: String?, val fetchedAt: Long)

class DseRepo(private val ctx: Context) {
    private val cacheFile get() = File(ctx.filesDir, "dse_quotes.tsv")

    suspend fun fetchQuotes(): QuoteSnapshot = withContext(Dispatchers.IO) {
        val html = Net.get("https://www.dsebd.org/latest_share_price_scroll_l.php", 30000)
        val list = Parsers.parseDsePrices(html)
        if (list.isEmpty()) throw IOException("Could not read the DSE price table")
        val snap = QuoteSnapshot(list.associateBy { it.code }, Parsers.parseDseStamp(html), System.currentTimeMillis())
        try {
            val sb = StringBuilder()
            sb.append(snap.stamp ?: "").append('\t').append(snap.fetchedAt).append('\n')
            for (q in list) {
                sb.append(q.code).append('\t').append(q.ltp).append('\t').append(q.high).append('\t').append(q.low).append('\t')
                    .append(q.close).append('\t').append(q.ycp).append('\t').append(q.change).append('\t')
                    .append(q.trades).append('\t').append(q.valueMn).append('\t').append(q.volume).append('\n')
            }
            cacheFile.writeText(sb.toString())
        } catch (e: Exception) {
        }
        snap
    }

    suspend fun cachedQuotes(): QuoteSnapshot? = withContext(Dispatchers.IO) {
        try {
            if (!cacheFile.exists()) return@withContext null
            val lines = cacheFile.readLines()
            val head = lines.first().split('\t')
            val map = LinkedHashMap<String, Quote>()
            for (l in lines.drop(1)) {
                val p = l.split('\t')
                if (p.size < 10) continue
                map[p[0]] = Quote(p[0], p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toDouble(), p[5].toDouble(),
                    p[6].toDouble(), p[7].toInt(), p[8].toDouble(), p[9].toLong())
            }
            QuoteSnapshot(map, head[0].ifEmpty { null }, head.getOrNull(1)?.toLongOrNull() ?: 0L)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun companyName(code: String): String? = withContext(Dispatchers.IO) {
        try {
            Parsers.parseCompanyName(Net.get("https://www.dsebd.org/displayCompany.php?name=${Net.enc(code)}", 20000))
        } catch (e: Exception) {
            null
        }
    }

    /** Company news from Google News RSS, restricted to the last two months and to items really about the company. */
    suspend fun news(code: String, name: String?): List<RssItem> = withContext(Dispatchers.IO) {
        val short = name?.replace(Regex("(?i)\\b(limited|ltd\\.?|plc|company)\\b"), "")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val q = if (short.length >= 4) "\"$short\" when:60d"
        else "\"$code\" (DSE OR \"Dhaka Stock Exchange\" OR dividend OR shares) when:60d"
        val xml = Net.get("https://news.google.com/rss/search?q=${Net.enc(q)}&hl=en-BD&gl=BD&ceid=BD:en", 20000)
        val cutoff = LocalDate.now(DHAKA).minusMonths(2).atStartOfDay(DHAKA).toInstant().toEpochMilli()
        Parsers.parseRss(xml)
            .filter { it.pubMillis >= cutoff && Parsers.isAbout(it, code, name) }
            .distinctBy { it.title.lowercase().take(80) }
            .take(8)
    }

    fun toEntity(code: String, r: RssItem): NewsItem {
        val twoMonths = Instant.ofEpochMilli(r.pubMillis).atZone(DHAKA).plusMonths(2).toInstant().toEpochMilli()
        return NewsItem(
            id = code + "|" + r.title.lowercase().hashCode(), code = code, title = r.title, link = r.link,
            source = r.source, summary = r.summary.take(300), pubMillis = r.pubMillis,
            fetchedAt = System.currentTimeMillis(), expiresAt = twoMonths
        )
    }
}
