package com.novaone.app.core

import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Quote(
    val code: String,
    val ltp: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val ycp: Double,
    val change: Double,
    val trades: Int,
    val valueMn: Double,
    val volume: Long
) {
    val changePct: Double get() = if (ycp > 0) (ltp - ycp) / ycp * 100.0 else 0.0
}

data class RssItem(
    val title: String,
    val link: String,
    val pubMillis: Long,
    val source: String,
    val summary: String
)

object Parsers {
    private val OPT = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    private val ROW = Regex("<tr[^>]*>(.*?)</tr>", OPT)
    private val CELL = Regex("<t[dh][^>]*>(.*?)</t[dh]>", OPT)
    private val TAGS = Regex("<[^>]+>")

    fun decodeEntities(s: String): String = s
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&#x27;", "'")
        .replace("&#8211;", "–").replace("&#8212;", "—").replace("&#8217;", "’").replace("&#8216;", "‘")
        .replace("&#8220;", "“").replace("&#8221;", "”")

    fun clean(s: String): String =
        decodeEntities(TAGS.replace(s, " ")).replace(Regex("\\s+"), " ").trim()

    private fun num(s: String): Double? {
        val t = s.replace(",", "").trim()
        if (t.isEmpty() || t == "-" || t == "--") return null
        return t.toDoubleOrNull()
    }

    /**
     * dsebd.org "Latest Share Price" table. Column order (verified against public DSE scrapers):
     * # | TRADING CODE | LTP | HIGH | LOW | CLOSEP | YCP | CHANGE | TRADE | VALUE (mn) | VOLUME
     */
    fun parseDsePrices(html: String): List<Quote> {
        val out = ArrayList<Quote>()
        for (r in ROW.findAll(html)) {
            val cells = CELL.findAll(r.groupValues[1]).map { clean(it.groupValues[1]) }.toList()
            if (cells.size < 11) continue
            if (cells[0].toIntOrNull() == null) continue
            val code = cells[1]
            if (code.isEmpty() || code.length > 30 || code.contains(' ')) continue
            val ltp = num(cells[2]) ?: 0.0
            out.add(
                Quote(
                    code = code,
                    ltp = ltp,
                    high = num(cells[3]) ?: 0.0,
                    low = num(cells[4]) ?: 0.0,
                    close = num(cells[5]) ?: 0.0,
                    ycp = num(cells[6]) ?: 0.0,
                    change = num(cells[7]) ?: 0.0,
                    trades = (num(cells[8]) ?: 0.0).toInt(),
                    valueMn = num(cells[9]) ?: 0.0,
                    volume = (num(cells[10]) ?: 0.0).toLong()
                )
            )
        }
        return out
    }

    /** "Latest Share Price On Dec 02, 2026 at 2:30 PM" style stamp, if present. */
    fun parseDseStamp(html: String): String? {
        val m = Regex("Latest\\s+Share\\s+Price\\s+On\\s*(?:<[^>]*>\\s*)*([^<]{6,60})", OPT).find(html) ?: return null
        return clean(m.groupValues[1]).ifEmpty { null }
    }

    fun parseCompanyName(html: String): String? {
        val m = Regex("Company\\s*Name\\s*:?\\s*(?:<[^>]*>\\s*)*([^<]{2,120})", OPT).find(html)
        val n = m?.let { clean(it.groupValues[1]) }
        if (!n.isNullOrEmpty()) return n
        val t = Regex("<title>(.*?)</title>", OPT).find(html)?.let { clean(it.groupValues[1]) }
        return t?.substringBefore(" - ")?.substringBefore(" | ")?.ifEmpty { null }
    }

    private fun xmlText(block: String, tag: String): String {
        val m = Regex("<$tag[^>]*>(.*?)</$tag>", OPT).find(block) ?: return ""
        var v = m.groupValues[1].trim()
        if (v.startsWith("<![CDATA[")) v = v.removePrefix("<![CDATA[").removeSuffix("]]>")
        return v
    }

    fun parsePubDate(s: String): Long? = try {
        ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }

    /** Parses an RSS 2.0 feed (e.g. Google News search RSS). */
    fun parseRss(xml: String): List<RssItem> {
        val out = ArrayList<RssItem>()
        for (m in Regex("<item>(.*?)</item>", OPT).findAll(xml)) {
            val b = m.groupValues[1]
            var title = clean(xmlText(b, "title"))
            val link = decodeEntities(xmlText(b, "link")).trim()
            val pub = parsePubDate(xmlText(b, "pubDate")) ?: continue
            var source = clean(xmlText(b, "source"))
            val desc = clean(decodeEntities(xmlText(b, "description")))
            if (source.isEmpty() && title.contains(" - ")) source = title.substringAfterLast(" - ")
            if (title.endsWith(" - $source") && source.isNotEmpty()) title = title.removeSuffix(" - $source")
            if (title.isEmpty() || link.isEmpty()) continue
            out.add(RssItem(title, link, pub, source.ifEmpty { "News" }, if (desc == title) "" else desc))
        }
        return out
    }

    /** Is the item really about this company (code as a whole word, or the leading words of its name)? */
    fun isAbout(item: RssItem, code: String, companyName: String?): Boolean {
        val text = item.title + " " + item.summary
        val whole = Regex("(?<![A-Za-z0-9])" + Regex.escape(code) + "(?![A-Za-z0-9])", RegexOption.IGNORE_CASE).containsMatchIn(text)
        if (whole) {
            if (code.length >= 3) return true
            // very short codes (e.g. "GP") are ambiguous: also require stock-market context words
            if (Regex("DSE|Dhaka Stock|share|stock|dividend|EPS|NAV", RegexOption.IGNORE_CASE).containsMatchIn(text)) return true
        }
        val name = companyName?.replace(Regex("(?i)\\b(limited|ltd\\.?|plc|company|co\\.)\\b"), "")?.trim().orEmpty()
        if (name.length >= 4 && text.contains(name, ignoreCase = true)) return true
        return false
    }

    private val DECL = Regex("declar|recommend|approv|propos|announc|gives|pays|ঘোষণা|সুপারিশ|অনুমোদন", RegexOption.IGNORE_CASE)
    private val DIV = Regex("dividend|bonus share|লভ্যাংশ|ডিভিডেন্ড", RegexOption.IGNORE_CASE)
    private val PCT = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|শতাংশ)\\s*(cash|stock|bonus|নগদ|বোনাস)?", RegexOption.IGNORE_CASE)

    /** Dividend declaration found in a news item, or null. Never invents numbers. */
    fun extractDividend(item: RssItem): DividendFact? {
        val text = item.title + " " + item.summary
        if (!DIV.containsMatchIn(text) || !DECL.containsMatchIn(text)) return null
        val lower = text.lowercase(Locale.ROOT)
        val hasCash = lower.contains("cash") || text.contains("নগদ")
        val hasStock = lower.contains("stock") || lower.contains("bonus") || text.contains("বোনাস")
        val kind = when {
            hasCash && hasStock -> "Cash + Stock"
            hasCash -> "Cash"
            hasStock -> "Stock"
            else -> "Dividend"
        }
        val parts = PCT.findAll(item.title).map {
            val k = it.groupValues[2].lowercase(Locale.ROOT)
            val label = when (k) { "cash", "নগদ" -> " cash"; "stock", "bonus", "বোনাস" -> " stock"; else -> "" }
            it.groupValues[1] + "%" + label
        }.toList()
        val date = java.time.Instant.ofEpochMilli(item.pubMillis).atZone(DHAKA).toLocalDate()
        return DividendFact(kind, if (parts.isEmpty()) null else parts.joinToString(", "), date)
    }
}

// ---------------------------------------------------------------- holidays (pure model + logic)

data class Holiday(
    val date: LocalDate,
    val bn: String,
    val en: String,
    val type: String,          // general | executive | optional
    val religious: Boolean,
    val provisional: Boolean,
    val region: String? = null // e.g. "CHT" = Hill districts only
)

object HolidayLogic {
    /** Upcoming = date >= today. Passed holidays drop out automatically; the next one moves up. */
    fun upcoming(all: List<Holiday>, today: LocalDate, limit: Int): List<Holiday> =
        all.filter { !it.date.isBefore(today) }.sortedBy { it.date }.take(limit)

    fun inMonth(all: List<Holiday>, year: Int, month: Int): List<Holiday> =
        all.filter { it.date.year == year && it.date.monthValue == month }.sortedBy { it.date }

    fun on(all: List<Holiday>, d: LocalDate): List<Holiday> = all.filter { it.date == d }

    /** Distinct calendar days in the month on which a holiday falls. */
    fun dayCount(all: List<Holiday>, year: Int, month: Int): Int =
        inMonth(all, year, month).map { it.date }.distinct().size
}
